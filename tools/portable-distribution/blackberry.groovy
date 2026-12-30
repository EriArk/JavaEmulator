// SPDX-License-Identifier: GPL-3.0-only
// Run with Groovy 3 from the project root. Exercise the actual archive selection
// expressions with temporary marker files. This does not invoke Gradle or load native code.
import java.nio.file.Files

def shell = new GroovyShell()
def decoder = 'arm64-v8a/libabyssbadarar.so'
def credits = ['libarchive-COPYING', 'unarr-AUTHORS', 'unarr-COPYING']
def script = new File(args ? args[0] : 'engines/blackberry/bridge/build.gradle').text
def selection = script.substring(script.indexOf('\n//', script.indexOf("dependsOn sticker, scripts")))
def exception = 'class GradleException extends RuntimeException { GradleException(String s) { super(s) } }\n'
def cod = shell.parse(exception + selection)
def source = new File('engines/bada/bridge/build.gradle').text
def bada = shell.parse(exception + source.substring(source.indexOf('def core'), source.indexOf('android {')) +
        '\nreturn marmalade')
assert source.contains("if (marmalade) {") && source.contains("srcDir rootProject.file('build/bada/jni')")

int cases = 0
def check = { String mode, boolean brew, boolean staged, String notices, boolean release, String error ->
    File root = Files.createTempDirectory('cod-bridge-').toFile()
    try {
        def mark = { path ->
            def file = new File(root, path)
            file.parentFile.mkdirs()
            file.text = 'marker'
        }
        if (staged) mark('build/bada/jni/' + decoder)
        if (notices) {
            credits.each { mark("build/$notices/assets/licenses/$notices/$it") }
            if (error) new File(root, "build/$notices/assets/licenses/$notices/unarr-AUTHORS").text = ''
        }
        def props = [platformRelease:release.toString(), badaCore:mode == 'default' ? null : mode]
        def projects = [':brew-probe':brew, ':bada-probe':mode != null]
        def inputs = [:], outputs = [:], roots = [], deps = []
        def current
        def main = ['jniLibs', 'assets'].collectEntries { [(it):[srcDir:{ dir -> roots << dir }]] }
        def binding = new Binding([
            providers:[gradleProperty:{ k -> [orNull:props[k], getOrElse:{ fallback -> props[k] ?: fallback }] }],
            rootProject:[file:{ p -> new File(root, p) }, findProject:{ k -> projects[k] ? k : null }],
            layout:[buildDirectory:[dir:{ p -> p }]], android:[sourceSets:[main:main]], Sync:'Sync',
            tasks:[register:{ name, type, action ->
                       assert type == 'Sync'
                       current = name
                       action()
                       name
                   }, named:{ name -> assert name == 'preBuild'; [configure:{ action -> action() }] }],
            dependsOn:{ task -> deps << task },
            from:{ path, action ->
                inputs[current] = [root.toPath().relativize(path.toPath()).toString()]
                action()
            },
            include:{ names -> inputs[current].addAll(names instanceof Collection ? names : [names]) },
            into:{ dir -> outputs[current] = dir }
        ])
        bada.binding = binding
        boolean shared = mode != null && bada.run()
        cod.binding = binding
        try {
            cod.run()
            assert !error
        } catch (RuntimeException e) {
            assert error && e.class.simpleName == 'GradleException' && e.message.contains(error): e
            ++cases
            return
        }
        def selected = [:]
        if (staged && !shared) {
            selected.prepareCodRarDecoder = ['build/bada/jni', decoder]
            assert outputs.prepareCodRarDecoder == 'generated/rar/jni'
            assert roots.contains('generated/rar/jni')
            if (!brew) {
                selected.prepareCodRarNotices = ["build/$notices/assets/licenses/$notices".toString()] + credits
                assert outputs.prepareCodRarNotices == 'generated/rar/assets/licenses/brew'
                assert roots.contains('generated/rar/assets')
            }
        }
        assert inputs == selected
        assert roots.size() == selected.size()
        assert deps == selected.keySet().toList()
        ++cases
    } finally {
        assert root.deleteDir()
    }
}
for (mode in ['osp', null, 'default', 'marmalade', 'both']) {
    check(mode, true, true, null, mode == null, null)
    check(mode, false, true, 'brew', false, null)
}
check('osp', false, true, 'bada', false, null)
check('osp', false, true, 'brew', false, 'RAR notices')
check('osp', false, false, null, false, null)
check(null, true, false, null, true, 'ARM64 BlackBerry')
println "BlackBerry RAR decoder and notice selections passed ($cases cases)"
