// SPDX-License-Identifier: GPL-3.0-only
// Evaluate the actual settings and host selection with in-memory Gradle stand-ins.
// Run from the checkout root. This does not resolve dependencies or execute AGP.
assert args.size() == 1 : 'Pass a fresh directory for the projected BuildConfig.java files'
def out = new File(args[0])
assert out.mkdirs()
def shell = new GroovyShell()
shell.classLoader.parseClass("""package com.android.build.api.attributes
class BuildTypeAttr { static final String ATTRIBUTE = 'BuildType' }""")
def stub = 'class GradleException extends RuntimeException { GradleException(String s) { super(s) } }\n'
def text = new File('settings.gradle').text
def settings = shell.parse(stub + text.substring(text.indexOf('def publicSet'), text.indexOf("if (providers.gradleProperty('wipiProbe')")))
text = new File('app/build.gradle').text
def defaults = text.substring(text.indexOf("buildConfigField 'boolean', 'HANDHELD_MODE'"), text.indexOf('vectorDrawables.useSupportLibrary'))
def common = text.substring(text.indexOf("if (gradle.ext.has('releaseHandhelds'))"), text.indexOf("if (findProject(':wipi-probe')"))
def mame = text.substring(text.indexOf('def mameHandhelds'), text.indexOf('def midletArchivesBaseName'))
def app = shell.parse(stub + mame + defaults.readLines().findAll { !it.contains("buildConfigField 'String'") }.join('\n') + '\n' + common)
def selection = shell.parse(stub + new File('engines/handheld/preview.gradle').text)
def xml = javax.xml.parsers.DocumentBuilderFactory.newNSInstance()
def overlay = xml.newDocumentBuilder().parse(new File('app/src/fdroidDebug/AndroidManifest.xml'))
def application = overlay.getElementsByTagName('application').item(0)
assert application.getAttributeNS('http://schemas.android.com/apk/res/android', 'appComponentFactory') ==
        '${fdroidComponentFactory}'
assert application.getAttributeNS('http://schemas.android.com/tools', 'replace').split(',')*.trim()
        .contains('android:appComponentFactory')
def run = { props, boolean preview ->
    def production = props.portableCandidate == 'public'
    def tester = props.portableCandidate == 'tester'
    def modules = [:], added = [], excluded = [], flags = [:], variants = [], projects = []
    def record = { type, name, value -> assert type == 'boolean'; flags[name] = value }
    def sources = [srcDir:{ p -> added << p.toString() }, srcDirs:{ Object... paths -> added.addAll(paths*.toString()) },
                   exclude:{ p -> excluded << p }]
    def main = [java:sources, res:sources, assets:sources]
    def config = [buildConfigField:record, manifestPlaceholders:[:]]
    def android = [defaultConfig:config, sourceSets:[main:main, debug:[java:sources], release:[java:sources], androidTest:[java:sources]],
        buildTypes:[debug:[buildConfigField:record], release:[buildConfigField:record, proguardFile:{ p -> }]],
        packagingOptions:[jniLibs:[pickFirsts:[]]], variantFilter:{ filter ->
            for (flavor in ['fdroid', 'phone', 'google']) for (kind in ['debug', 'release']) {
                def v = [flavors:[[name:flavor]], buildType:[name:kind]]
                filter(v)
                if (!v.ignore) variants << flavor + '-' + kind
            }
        }]
    def types = [:]
    def ext = [:]
    ext.has = { key -> ext.containsKey(key) }
    def inputs = new Binding([
        gradle:[startParameter:[projectProperties:props], ext:ext], android:android, symbianEnabled:true,
        manifestPlaceholders:config.manifestPlaceholders, buildConfigField:record,
        providers:[gradleProperty:{ k -> [orNull:props[k], getOrElse:{ fallback -> props[k] ?: fallback }] }],
        include:{ k -> assert modules.put(k.toString(), [:]) == null },
        project:{ k -> assert modules.containsKey(k.toString()); modules[k.toString()] },
        findProject:{ k -> modules[k.toString()] }, file:{ path -> path.toString() },
        rootProject:[file:{ path -> path.toString() }],
        objects:[named:{ type, name -> assert type.name == 'com.android.build.api.attributes.BuildTypeAttr'; name }],
        dependencies:[add:{ scope, module, end = null ->
            if (module instanceof Map) {
                projects << [scope, module.projectDir]
                if (end) end([attributes:{ configure ->
                    configure([attribute:{ key, value ->
                        assert key == 'BuildType'
                        assert types.put(module.projectDir, value) == null
                    }])
                }])
            }
        }],
        apply:{ entry -> assert entry.from == 'engines/handheld/preview.gradle'; selection.run() }
    ])
    [settings, app, selection].each { it.binding = inputs }
    settings.run()
    app.run()
    def factory = config.manifestPlaceholders.fdroidComponentFactory
    assert factory == (preview ? 'io.github.eriark.abyssme.wp7.EngineFactory' : 'androidx.core.app.CoreComponentFactory')
    assert variants == (production ? ['fdroid-release'] : preview ? ['fdroid-debug'] : ['fdroid-debug', 'fdroid-release'])
    assert types == (preview && !production ? ['engines/tamagotchi/bridge':'release'] : [:])
    assert projects.collect { it[1] }.toSet() == modules.values()*.projectDir.toSet()
    assert modules.size() == (tester ? 61 : preview ? 60 : 45) && modules.size() == projects.size()
    assert projects.count { it[0] == 'debugImplementation' } == (tester ? 16 : preview && !production ? 15 : 0)
    assert projects.count { it[0] == 'releaseImplementation' } == (production ? 15 : 0)
    assert added.count('engines/gp2x/host') == 1 && added.count('engines/exen/host') == 1
    assert modules.containsKey(':pmb887x-probe') == tester
    if (preview) {
        assert android.buildTypes.debug.applicationIdSuffix == (production ? null : tester ? '.app.dingoocheck.debug' : '.jointcheck.debug')
        assert flags.JOINT_PREVIEW == (!tester && !production).toString()
        assert flags.PMB887X_PORTABLE == tester.toString()
        assert flags.PMB887X_PROBE == tester.toString()
        assert excluded.contains('io/github/eriark/abyssme/gameking/Ball*.java')
        assert added.containsAll(['engines/winphone/host', 'engines/gp2x/mobile/java',
                                  'engines/gp2x/motorola-portable/java', 'engines/pocketpc/host'])
    } else {
        assert !added.contains('engines/gp2x/mobile/java') && !flags.containsKey('JOINT_PREVIEW')
    }
    def file = new File(out, production ? 'expanded.java' : tester ? 'tester.java' : preview ? 'preview.java' : 'public.java')
    file.text = flags.collect { key, value -> "public static final boolean $key = $value;" }.join('\n') + '\n'
}
def release = [platformRelease:'true', symbianRelease:'true']
def joint = [portablePreview:'true', symbianRelease:'true']
def command = new File('tools/remote-build/container-build.sh').text
def block = command.substring(command.indexOf('-PpicosystemProbe='), command.indexOf('-PbadaCore=osp') + '-PbadaCore=osp'.size())
(block =~ /-P(\w+)=(\w+)/).each { item -> joint[item[1]] = item[2] }
run(release, false)
run(joint, true)
def expanded = joint.findAll { key, value -> key != 'portablePreview' } + [portableCandidate:'public', unsignedRelease:'true']
def tester = expanded + [portableCandidate:'tester', unsignedRelease:'false', pmb887xProbe:'true', pmbCore:'portable']
run(expanded, true)
run(tester, true)
def bad = [release + [gp32Probe:'true'], joint + release, joint + [unsignedRelease:'true'],
           joint + [symbianRelease:'false'], joint + [armv7:'true'], joint + [pmb887xProbe:'true'],
           joint + [psionProbe:'true'], joint + [unexpectedProbe:'true'], joint + [extraCore:'both']]
joint.keySet().findAll { it.endsWith('Core') || it.endsWith('Probe') }.each { key ->
    bad << joint + [(key):key.endsWith('Core') ? 'both' : 'false']
}
bad.addAll([expanded + [unsignedRelease:'false'], expanded + [pmbCore:'portable'],
            expanded + [pmb887xProbe:'true'], expanded + [portablePreview:'true'],
            tester + [unsignedRelease:'true'], tester + [pmbCore:'private'],
            tester + [pmb887xProbe:'false'], tester + [portableCandidate:'unknown']])
for (props in bad) {
    try {
        run(props, true)
        assert false : "Accepted invalid options $props"
    } catch (RuntimeException expected) {
        assert expected.class.simpleName == 'GradleException' : expected
    }
}
println "Public and preview projections passed, rejected " + bad.size() + " invalid selections"
