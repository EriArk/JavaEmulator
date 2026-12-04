// SPDX-License-Identifier: GPL-3.0-only
use jni::JNIEnv;
use jni::objects::{JClass, JFloatArray, JIntArray, JString};
use jni::sys::{jboolean, jint, jstring};
use std::{cell::RefCell, fs, path::PathBuf, time::Duration};
use zeebx::handset::{
    display,
    input::{Key, PenEvent, PenKind},
    launch,
};
use zeebx::session::{Session, Step};
use zeebx::storage::StoragePaths;

// The activity creates and drives the non-Send JIT on Android's UI thread.
struct Game {
    session: Session,
    pad: Option<zeebx::input::Pad>,
    axes: [i32; 4],
    argb: Vec<i32>,
    state: PathBuf,
    error: Option<String>,
    stopped: bool,
    last_screen_writes: Option<u64>,
}
thread_local! { static GAME: RefCell<Option<Game>> = const { RefCell::new(None) }; }

static MIXER: std::sync::Mutex<Option<zeebx::audio::Mixer>> = std::sync::Mutex::new(None);

fn message(env: &JNIEnv, text: Option<String>) -> jstring {
    text.and_then(|s| env.new_string(s).ok())
        .map_or(std::ptr::null_mut(), |s| s.into_raw())
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_io_github_eriark_abyssme_brew_BrewCore_open(
    mut env: JNIEnv,
    _: JClass,
    module: JString,
    saves: JString,
    background: jint,
    console: jboolean,
) -> jint {
    let mut start = || -> Result<i32, String> {
        let path = PathBuf::from(String::from(
            env.get_string(&module).map_err(|e| e.to_string())?,
        ));
        let root = PathBuf::from(String::from(
            env.get_string(&saves).map_err(|e| e.to_string())?,
        ));
        let storage = StoragePaths::from_root(&root);
        storage.create_dirs().map_err(|e| e.to_string())?;
        let session = if console != 0 {
            Session::start_software_with_storage(
                &path,
                [Some(zeebx::input::bindings::Aparelho::Controle), None],
                Default::default(),
                &storage,
            )
            .map_err(|e| e.to_string())?
        } else {
            let package = launch::read(&path).map_err(|e| e.to_string())?;
            // Rush Marine's two handset editions use different artwork and both
            // draw transparent PNGs onto sprite sheets keyed to black.
            let rush_marine_size = match package.module_sha256.as_str() {
                "682fdc7608fdc9846a95119e9ede4ce3d33227384b6e59908deb713d17496302" => Some((176, 220)), // 1.0.7
                "e6335ec88581199227aeaba40412bd53c61ed4c80f95b07c02d575b36c156840" => Some((128, 160)), // 1.1.11
                _ => None,
            };
            let mut geometry = display::automatic(&package.module_sha256, &path).geometry;
            if let Some((width, height)) = rush_marine_size {
                geometry.width = width;
                geometry.height = height;
            }
            // Pac-Man also needs a black initial buffer for its opaque maze.
            let black = match background {
                1 => true,
                2 => false,
                _ => rush_marine_size.is_some() || package.module_sha256.eq_ignore_ascii_case(
                    "326b120e0af36ab50824159b3ad301bbe3b10e564730dfaa08ceaef4edec46a7",
                ),
            };
            Session::start_handset_with_bitmap_background(&path, geometry, &storage, None, black)
                .map_err(|error| match error {
                    zeebx::session::StartError::NotLoadable(reason) => reason,
                    other => other.to_string(),
                })?
        };
        let width = session.screen().width() as usize;
        let height = session.screen().height() as usize;
        let mut session = session;
        *MIXER.lock().unwrap() = Some(session.grava_audio(48000));
        GAME.set(Some(Game {
            session,
            axes: [0; 4],
            pad: (console != 0).then(zeebx::input::Pad::default),
            argb: vec![0; width * height],
            state: root.join("checkpoint.bin"),
            error: None,
            stopped: false,
            last_screen_writes: None,
        }));
        Ok(((width as i32) << 16) | height as i32)
    };
    match start() {
        Ok(dimensions) => dimensions,
        Err(error) => {
            let _ = env.throw_new("java/io/IOException", error);
            0
        }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_io_github_eriark_abyssme_brew_BrewCore_frame(
    env: JNIEnv,
    _: JClass,
    out: JIntArray,
) -> jint {
    GAME.with_borrow_mut(|game| {
        let Some(g) = game else { return -1 };
        if g.stopped {
            return -1;
        }
        // Console games can queue several 2D display updates inside one guest
        // callback. Present one per tick: the core waits for the queue to drain
        // before advancing. The handset step handles its own display queue.
        let console = !g.session.is_handset();
        let intermediate = console && g.session.mostra_quadro_intermediario();
        let step = if intermediate {
            Step::Presented
        } else {
            g.session.step(Duration::from_millis(5), true)
        };
        match step {
            Step::Stopped => {
                g.stopped = true;
                if !g.session.saiu_normalmente() {
                    g.error = g.session.stopped_reason();
                }
                return -1;
            }
            Step::Presented => {}
            // A single console 2D update writes straight to the framebuffer
            // and need not produce a GL swap or a Presented result.
            _ if g.last_screen_writes.is_none()
                || (console && g.last_screen_writes != Some(g.session.screen().escritas())) => {}
            _ => return 0,
        }
        g.session.materializa_quadro_gl();
        let screen = g.session.screen();
        // After a queued snapshot, show the live framebuffer even if its write
        // counter happens to match the snapshot's.
        g.last_screen_writes = (!intermediate).then(|| screen.escritas());
        if screen.pixels().len() != g.argb.len() {
            g.error = Some("The guest changed display dimensions".into());
            g.stopped = true;
            return -1;
        }
        for (dst, &rgb) in g.argb.iter_mut().zip(screen.pixels()) {
            let n = u32::from(rgb);
            let r = (n >> 11) * 255 / 31;
            let green = ((n >> 5) & 63) * 255 / 63;
            let b = (n & 31) * 255 / 31;
            *dst = (0xff000000 | r << 16 | green << 8 | b) as i32;
        }
        i32::from(env.set_int_array_region(&out, 0, &g.argb).is_ok())
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_io_github_eriark_abyssme_brew_BrewCore_key(
    _: JNIEnv,
    _: JClass,
    index: jint,
    down: jboolean,
) {
    GAME.with_borrow_mut(|game| {
        if let (Some(g), Some(&key)) = (game, Key::ALL.get(index as usize)) {
            let _ = g.session.set_handset_key(key, down != 0);
        }
    });
}

fn update_pad(g: &mut Game) {
    if let Some(mut pad) = g.pad {
        // A digital D-pad also steers axis-only games on stickless handhelds.
        pad.espelha_o_direcional_nos_eixos();
        for (i, value) in g.axes.iter().copied().enumerate() {
            if value != 0 {
                pad.set_axis(i, value);
            }
        }
        g.session.set_port_pad(0, pad);
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_io_github_eriark_abyssme_brew_BrewCore_axes(
    _: JNIEnv,
    _: JClass,
    lx: f32,
    ly: f32,
    rx: f32,
    ry: f32,
) {
    GAME.with_borrow_mut(|game| {
        if let Some(g) = game {
            g.axes = [lx, ly, rx, ry].map(|n| (n.clamp(-1.0, 1.0) * 128.0).round() as i32);
            update_pad(g);
        }
    });
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_io_github_eriark_abyssme_brew_BrewCore_pad(
    _: JNIEnv,
    _: JClass,
    index: jint,
    down: jboolean,
) {
    GAME.with_borrow_mut(|game| {
        if let Some(g) = game {
            if let Some(pad) = &mut g.pad {
                if (0..zeebx::input::BUTTONS as i32).contains(&index) {
                    pad.press(index as usize, down != 0);
                    update_pad(g);
                }
            }
        }
    });
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_io_github_eriark_abyssme_brew_BrewCore_pen(
    _: JNIEnv,
    _: JClass,
    action: jint,
    x: jint,
    y: jint,
) {
    let kind = match action {
        0 => PenKind::Down,
        1 => PenKind::Move,
        2 => PenKind::Up,
        _ => return,
    };
    GAME.with_borrow_mut(|game| {
        if let Some(g) = game {
            let _ = g.session.set_handset_pen(PenEvent {
                kind,
                x: x as u16,
                y: y as u16,
            });
        }
    });
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_io_github_eriark_abyssme_brew_BrewCore_pause(
    _: JNIEnv,
    _: JClass,
    paused: jboolean,
) {
    GAME.with_borrow_mut(|game| {
        if let Some(g) = game {
            if paused != 0 {
                if let Some(pad) = &mut g.pad {
                    *pad = Default::default();
                    g.session.set_port_pad(0, *pad);
                } else {
                    g.session.release_handset_keys();
                }
            }
            g.session.congela_o_som(paused != 0);
        }
    });
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_io_github_eriark_abyssme_brew_BrewCore_checkpoint(
    env: JNIEnv,
    _: JClass,
    load: jboolean,
) -> jstring {
    let error = GAME
        .with_borrow_mut(|game| -> Result<(), String> {
            let g = game.as_mut().ok_or("Game closed")?;
            if load != 0 {
                let data = fs::read(&g.state).map_err(|e| e.to_string())?;
                g.session
                    .restaura_estado(&data)
                    .map_err(|e| e.to_string())?;
                g.last_screen_writes = None;
            } else {
                g.session.pode_salvar()?;
                let temp = g.state.with_extension("tmp");
                fs::write(&temp, g.session.grava_estado())
                    .and_then(|_| fs::rename(temp, &g.state))
                    .map_err(|e| e.to_string())?;
            }
            Ok(())
        })
        .err();
    message(&env, error)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_io_github_eriark_abyssme_brew_BrewCore_error(
    env: JNIEnv,
    _: JClass,
) -> jstring {
    message(
        &env,
        GAME.with_borrow(|game| game.as_ref().and_then(|g| g.error.clone())),
    )
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_io_github_eriark_abyssme_brew_BrewCore_close(_: JNIEnv, _: JClass) {
    GAME.set(None);
    *MIXER.lock().unwrap() = None;
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_io_github_eriark_abyssme_brew_BrewCore_audio(
    env: JNIEnv,
    _: JClass,
    out: JFloatArray,
) -> jint {
    let mixer = MIXER.lock().unwrap().clone();
    let Some(mixer) = mixer else { return 0 };
    let frames = env.get_array_length(&out).unwrap_or(0) as usize / 2;
    let pcm = mixer.render(frames);
    if env.set_float_array_region(&out, 0, &pcm).is_err() {
        return 0;
    }
    pcm.len() as jint
}
