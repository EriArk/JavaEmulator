// SPDX-License-Identifier: GPL-2.0-only
/* GP2X Linux device endpoints. The display companion exchanges samples and buttons with Android. */
#include <linux/fs.h>
#include <linux/init.h>
#include <linux/kfifo.h>
#include <linux/miscdevice.h>
#include <linux/module.h>
#include <linux/mutex.h>
#include <linux/poll.h>
#include <linux/soundcard.h>
#include <linux/uaccess.h>

static u32 buttons;
static int rate = 22050, channels = 2, format = AFMT_S16_LE, volume = 0x6464;
static DEFINE_KFIFO(samples, u8, 65536);
static DEFINE_MUTEX(audio_lock);
static DECLARE_WAIT_QUEUE_HEAD(space);
static unsigned int fragment = 2048, played;

static ssize_t gpio_read(struct file *f, char __user *buf, size_t n, loff_t *off)
{
    u32 keys = READ_ONCE(buttons);
    n = min(n, sizeof(keys));
    return copy_to_user(buf, &keys, n) ? -EFAULT : n;
}
static ssize_t host_keys(struct file *f, const char __user *buf, size_t n, loff_t *off)
{
    u32 keys;
    if (n != sizeof(keys) || copy_from_user(&keys, buf, n)) return -EINVAL;
    WRITE_ONCE(buttons, keys);
    return n;
}
static ssize_t pcm_write(struct file *f, const char __user *buf, size_t n, loff_t *off)
{
    unsigned int copied = 0;
    int rc;
    if (!n) return 0;
    for (;;) {
        if (mutex_lock_interruptible(&audio_lock)) return -ERESTARTSYS;
        rc = kfifo_from_user(&samples, buf, min_t(size_t, n, kfifo_avail(&samples)), &copied);
        mutex_unlock(&audio_lock);
        if (rc || copied) return rc ? rc : copied;
        if (f->f_flags & O_NONBLOCK) return -EAGAIN;
        if (wait_event_interruptible(space, !kfifo_is_full(&samples))) return -ERESTARTSYS;
    }
}
static ssize_t host_audio(struct file *f, char __user *buf, size_t n, loff_t *off)
{
    unsigned int copied = 0;
    int rc;
    mutex_lock(&audio_lock);
    rc = kfifo_to_user(&samples, buf, min_t(size_t, n, kfifo_len(&samples)), &copied);
    played += copied;
    mutex_unlock(&audio_lock);
    if (copied) wake_up_interruptible(&space);
    return rc ? rc : copied;
}
static long host_format(struct file *f, unsigned int cmd, unsigned long arg)
{
    u32 spec[] = {READ_ONCE(rate), READ_ONCE(channels), READ_ONCE(format)};
    if (cmd != 0x4701) return -ENOTTY;
    return copy_to_user((void __user *)arg, spec, sizeof(spec)) ? -EFAULT : 0;
}
static long dsp_ioctl(struct file *f, unsigned int cmd, unsigned long arg)
{
    int __user *p = (int __user *)arg;
    int value = 0;
    if ((_IOC_DIR(cmd) & _IOC_WRITE) && get_user(value, p)) return -EFAULT;
    switch (cmd) {
    case SNDCTL_DSP_RESET:
        mutex_lock(&audio_lock); kfifo_reset(&samples); played = 0; mutex_unlock(&audio_lock);
        wake_up_interruptible(&space); return 0;
    case SNDCTL_DSP_SYNC: case SNDCTL_DSP_POST: case SNDCTL_DSP_SETTRIGGER: return 0;
    case SNDCTL_DSP_GETCAPS: value = 0; break;
    case SNDCTL_DSP_GETFMTS: value = AFMT_S16_LE | AFMT_U8; break;
    case SNDCTL_DSP_SETFMT:
        if (value != AFMT_QUERY) WRITE_ONCE(format, value == AFMT_U8 ? AFMT_U8 : AFMT_S16_LE);
        value = READ_ONCE(format); break;
    case SNDCTL_DSP_SPEED: value = clamp(value, 4000, 96000); WRITE_ONCE(rate, value); break;
    case SNDCTL_DSP_CHANNELS: value = clamp(value, 1, 2); WRITE_ONCE(channels, value); break;
    case SNDCTL_DSP_STEREO: value = !!value; WRITE_ONCE(channels, 1 + value); break;
    case SNDCTL_DSP_SETFRAGMENT: fragment = 1U << clamp(value & 0xffff, 6, 15); return 0;
    case SNDCTL_DSP_GETBLKSIZE: value = fragment; break;
    case SNDCTL_DSP_GETOSPACE: {
        audio_buf_info info = { .bytes = kfifo_avail(&samples), .fragsize = fragment,
                                .fragstotal = kfifo_size(&samples)/fragment };
        info.fragments = info.bytes / fragment;
        return copy_to_user(p, &info, sizeof(info)) ? -EFAULT : 0;
    }
    case SNDCTL_DSP_GETODELAY: value = kfifo_len(&samples); break;
    case SNDCTL_DSP_GETOPTR: {
        count_info info = { .bytes = played, .ptr = played % kfifo_size(&samples), .blocks = 0 };
        return copy_to_user(p, &info, sizeof(info)) ? -EFAULT : 0;
    }
    default: return -ENOTTY;
    }
    return put_user(value, p);
}
static __poll_t dsp_poll(struct file *f, poll_table *table)
{
    poll_wait(f, &space, table);
    return kfifo_is_full(&samples) ? 0 : EPOLLOUT | EPOLLWRNORM;
}
static long mixer_ioctl(struct file *f, unsigned int cmd, unsigned long arg)
{
    int __user *p = (int __user *)arg;
    int value;
    switch (cmd) {
    case SOUND_MIXER_READ_DEVMASK: case SOUND_MIXER_READ_STEREODEVS:
        return put_user(SOUND_MASK_PCM | SOUND_MASK_VOLUME, p);
    case SOUND_MIXER_WRITE_PCM: case SOUND_MIXER_WRITE_VOLUME:
        if (get_user(value, p)) return -EFAULT;
        WRITE_ONCE(volume, value & 0x7f7f);
        fallthrough;
    case SOUND_MIXER_READ_PCM: case SOUND_MIXER_READ_VOLUME: return put_user(READ_ONCE(volume), p);
    default: return -ENOTTY;
    }
}
static const struct file_operations gpio_ops = {.read=gpio_read, .llseek=no_llseek};
static const struct file_operations host_ops = {.read=host_audio, .write=host_keys, .unlocked_ioctl=host_format};
static const struct file_operations dsp_ops = {.write=pcm_write, .unlocked_ioctl=dsp_ioctl, .poll=dsp_poll, .llseek=no_llseek};
static const struct file_operations mixer_ops = {.unlocked_ioctl=mixer_ioctl};
static struct miscdevice devices[] = {
    {.minor=MISC_DYNAMIC_MINOR,.name="GPIO",.fops=&gpio_ops,.mode=0666},
    {.minor=MISC_DYNAMIC_MINOR,.name="abyss-io",.fops=&host_ops,.mode=0600},
    {.minor=MISC_DYNAMIC_MINOR,.name="dsp",.fops=&dsp_ops,.mode=0666},
    {.minor=MISC_DYNAMIC_MINOR,.name="mixer",.fops=&mixer_ops,.mode=0666}
};
static int __init gp2x_init(void)
{
    unsigned int i;
    for (i=0; i<ARRAY_SIZE(devices); i++) {
        int rc=misc_register(&devices[i]);
        if (rc) return rc;
    }
    return 0;
}
device_initcall(gp2x_init);
