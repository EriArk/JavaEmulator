// SPDX-License-Identifier: GPL-3.0-only
#include <QApplication>
#include <QKeyEvent>
#include <QSocketNotifier>
#include <QTimer>
#include <QtPlugin>
#include <QtEndian>
#include "oplruntimegui.h"
#include "oplscreenwidget.h"
#include "asynchandle.h"
#include <jni.h>
#include <unistd.h>
#include <cerrno>
#include <cstdio>
Q_IMPORT_PLUGIN(QMinimalIntegrationPlugin)

namespace {
int stream;
void writeAll(const void* bytes, size_t count) {
    auto cursor = static_cast<const char*>(bytes);
    while (count) {
        ssize_t n = write(stream, cursor, count);
        if (n < 0 && errno == EINTR) continue;
        if (n <= 0) _exit(1);
        cursor += n;
        count -= n;
    }
}
void packet(char type, const void* bytes, uint32_t size) {
    uint32_t length = qToBigEndian(size);
    writeAll(&type, 1);
    writeAll(&length, sizeof(length));
    writeAll(bytes, size);
}
QString stringArg(JNIEnv* env, jstring value) {
    const jchar* data = env->GetStringChars(value, nullptr);
    QString result = QString::fromUtf16(reinterpret_cast<const char16_t*>(data), env->GetStringLength(value));
    env->ReleaseStringChars(value, data);
    return result;
}
}
// OpoLua generates mono 8 kHz signed PCM. Let Android's game audio track play it.
void abyssPlaySound(AsyncHandle* request, const QByteArray& pcm) {
    packet('A', pcm.constData(), pcm.size());
    QTimer::singleShot(pcm.size() / 16, request, [request]{ request->finished(0); });
}

extern "C" JNIEXPORT void JNICALL
Java_io_github_eriark_abyssme_psion_PsionGuest_run(JNIEnv* env, jclass, jstring root, jstring executable) {
    stream = dup(STDOUT_FILENO);
    if (stream < 0 || dup2(STDERR_FILENO, STDOUT_FILENO) < 0) _exit(2);
    char name[] = "Psion";
    int argc = 1;
    char* argv[] = {name, nullptr};
    qputenv("QT_QPA_PLATFORM", "minimal");
    QCoreApplication::setApplicationVersion("1");
    QApplication app(argc, argv);
    OplScreenWidget screen;
    auto* runtime = screen.getRuntime();
    runtime->setDeviceType(psionSeries3);
    runtime->setIgnoreOpoEra(true);
    runtime->setDrive(Drive::M, stringArg(env, root));
    screen.setScale(1);
    screen.resize(240, 80);
    screen.show();
    QObject::connect(runtime, &OplRuntime::runComplete, &screen, [&](const QString& error, const QString&) {
        auto message = error.toUtf8();
        packet('X', message.constData(), message.size());
        _exit(0);
    });
    bool pauseRequested = false;
    QByteArray pending;
    QSocketNotifier input(STDIN_FILENO, QSocketNotifier::Read);
    QObject::connect(&input, &QSocketNotifier::activated, [&] {
        char bytes[512];
        ssize_t n = read(STDIN_FILENO, bytes, sizeof(bytes));
        if (n <= 0) _exit(0);
        pending.append(bytes, n);
        int end;
        while ((end = pending.indexOf('\n')) >= 0) {
            auto parts = pending.first(end).split(' ');
            pending.remove(0, end + 1);
            if (parts.size() < 2) continue;
            int arg = parts[1].toInt();
            if (parts[0] == "P") {
                if (pauseRequested == bool(arg)) continue;
                pauseRequested = bool(arg);
                if (pauseRequested) runtime->pause();
                else runtime->unpause();
            } else if (parts[0] == "S") {
                int speed = qBound(1, 5 + (arg - 100) / 25, 9);
                runtime->setSpeed(static_cast<OplRuntime::Speed>(speed));
            } else if (parts[0] == "K" && parts.size() == 3) {
                QString text;
                if (arg >= 32 && arg <= 126) text = QChar(arg);
                if (arg == Qt::Key_Return) text = "\r";
                QKeyEvent key(parts[2] == "1" ? QEvent::KeyPress : QEvent::KeyRelease,
                    arg >= 'a' && arg <= 'z' ? arg - 32 : arg, Qt::NoModifier, text);
                runtime->keyEvent(key);
            }
        }
    });
    QImage previous;
    QTimer video;
    QObject::connect(&video, &QTimer::timeout, [&] {
        auto image = screen.grab().toImage().convertToFormat(QImage::Format_ARGB32);
        if (image != previous && image.size() == QSize(240, 80)) {
            packet('F', image.constBits(), image.sizeInBytes());
            previous = image;
        }
    });
    video.start(32);
    runtime->run(stringArg(env, executable));
    app.exec();
}
extern "C" jint JNI_OnLoad(JavaVM*, void*) { return JNI_VERSION_1_6; }
