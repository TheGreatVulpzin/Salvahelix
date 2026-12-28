/* Abre o Salvahelix com o Java que vem na pasta "java". */
#define UNICODE
#include <windows.h>
#include <wchar.h>

int WINAPI WinMain(HINSTANCE h, HINSTANCE p, LPSTR c, int s) {
    static wchar_t dir[4096], exe[4200], cmd[9000];
    STARTUPINFOW si = {0};
    PROCESS_INFORMATION pi = {0};
    DWORD n = GetModuleFileNameW(NULL, dir, 4096);
    while (n > 0 && dir[n - 1] != L'\\') n--;
    if (n > 0) dir[n - 1] = 0;
    swprintf(exe, 4200, L"%ls\\java\\bin\\javaw.exe", dir);
    swprintf(cmd, 9000, L"\"%ls\" -Xmx512m -Dsun.java2d.uiScale=1 --add-exports=java.desktop/com.sun.media.sound=ALL-UNNAMED -jar \"%ls\\app\\Salvahelix.jar\"", exe, dir);
    si.cb = sizeof si;
    if (!CreateProcessW(exe, cmd, NULL, NULL, FALSE, 0, NULL, dir, &si, &pi)) {
        MessageBoxW(NULL, L"N\u00e3o encontrei a pasta \"java\".\nExtraia o arquivo .zip inteiro antes de abrir o Salvahelix.", L"Salvahelix", MB_OK | MB_ICONERROR);
        return 1;
    }
    CloseHandle(pi.hThread);
    CloseHandle(pi.hProcess);
    return 0;
}
