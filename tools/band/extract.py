# Copies only what the band uses from midis2jam2, and removes the links to its menus.
import re,shutil,pathlib,sys
# Use: extract.py MIDIS2JAM2 OUT
S=pathlib.Path(sys.argv[1])/'app/src'; P='org/wysko/midis2jam2'
C=S/'commonMain/kotlin'; D=S/'desktopMain/kotlin'; O=pathlib.Path(sys.argv[2])
if O.exists(): shutil.rmtree(O)
for d in 'assets datastructure instrument manager midi particle session starter util world domain/settings'.split():
    shutil.copytree(C/P/d,O/P/d)
for f in ['midi/search','starter/ApplicationHelpers.kt','starter/Monitors.kt','starter/PerformanceWindow.kt','starter/configuration/AppPaths.kt']:
    p=O/P/f; shutil.rmtree(p) if p.is_dir() else p.unlink()
shutil.copy(C/'Platform.kt',O/'Platform.kt')
for f in ['manager/camera/DesktopCameraManager.kt','world/background/BackgroundFactory.desktop.kt','world/DebugTextEngine.desktop.kt','world/font/GlyphAtlasRasterizer.desktop.kt']:
    shutil.copy(D/P/f,O/P/f)
shutil.copy(D/'Platform.desktop.kt',O/'Platform.desktop.kt')
def sub(f,*t):
    p=O/P/f; s=p.read_text('utf8')
    for a,b in t:
        n=re.subn(a,b,s,flags=re.S|re.M); assert n[1],(f,a); s=n[0]
    p.write_text(s,'utf8',newline='\n')
# expect/actual -> one declaration
for p in O.rglob('*.kt'):
    s=p.read_text('utf8')
    s=re.sub(r'^(internal )?expect (fun|val) .*?(\)(: [\w<>?]+)?|: \w+)\n(?=\n|$|/|\}|[a-z@])','',s,flags=re.M|re.S)
    s=re.sub(r'^(internal )?actual ',lambda m:m[1] or '',s,flags=re.M)
    p.write_text(s,'utf8',newline='\n')
sub('starter/configuration/PerformanceConfig.kt',(r'^/\*\* Builds the \[PerformanceConfig.*\Z',''),(r'^import org.wysko.midis2jam2.domain.(HomeTabPersistor|settings.SettingsRepository)\n',''))
sub('starter/Midis2jam2Application.kt',(r'^import ch.qos.*?\n',''),(r'isMacOs\(\)','false'))
sub('util/Extensions.kt',(r'^import androidx.*?\n',''),(r'^fun Color.tintEnabled.*?\n',''))
sub('world/DebugTextEngine.kt',(r'^import (midis2jam2|org.jetbrains).*?\n',''),(r'listOf\(\s*Res.*?joinToString\(" \| "\)','""'))
(O/P/'util/ResourceToString.kt').unlink()
v=re.search(r'CURRENT_VERSION\b.*?= (\d+)',(O/P/'domain/settings/SettingsRepository.kt').read_text('utf8'))[1]
(O/P/'domain/settings/SettingsRepository.kt').unlink()
sub('domain/settings/AppSettings.kt',(r'AppSettingsCodec.CURRENT_VERSION',v))
shutil.rmtree(O/P/'session')
shutil.copytree(C/P/'session',O/P/'session')
for f in ['PerformanceSession.kt','LaunchRequest.kt','LoadStep.kt','PerformanceOutput.kt']: (O/P/'session'/f).unlink()
