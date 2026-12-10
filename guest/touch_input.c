/* SPDX-License-Identifier: LGPL-2.1-or-later */
/* TH08 1.00d input adapter for a local Windows copy run by Wine. */
#define WIN32_LEAN_AND_MEAN
#include <windows.h>
#include <dinput.h>
#include <math.h>
#include <stdint.h>
#include <string.h>
#include <wchar.h>

#define TOUCH_MAGIC 0x38485443u
#define GAME_BASE ((HMODULE)0x00400000u)
#define MOVE_SITE ((uint8_t*)0x0044ba8bu)
#define GAME_PLAYER ((uint8_t*)0x017d5ef8u)
#define REPLAY_MANAGER (*(uint8_t* volatile*)0x018b8a28u)

typedef struct {
    uint32_t sequence;
    uint32_t magic;
    uint32_t gesture;
    uint32_t active;
    float x;
    float y;
} TouchInput;

_Static_assert(sizeof(TouchInput) == 24, "Touch input file format");

static const volatile TouchInput *input;
static DWORD next_open;
static uint32_t last_gesture;
static float last_x;
static float last_y;
static BOOL was_active;

static const volatile TouchInput *open_input(void) {
    wchar_t path[MAX_PATH];
    DWORD length = GetModuleFileNameW(NULL, path, MAX_PATH);
    if (!length || length == MAX_PATH) return NULL;
    wchar_t *file = wcsrchr(path, L'\\');
    if (!file || (size_t)(file - path) + 1 + _countof(L".th08-touch") > MAX_PATH) return NULL;
    wcscpy(file + 1, L".th08-touch");

    HANDLE shared = CreateFileW(path, GENERIC_READ, FILE_SHARE_READ | FILE_SHARE_WRITE,
                                NULL, OPEN_EXISTING, FILE_ATTRIBUTE_NORMAL, NULL);
    if (shared == INVALID_HANDLE_VALUE) return NULL;
    HANDLE mapping = NULL;
    if (GetFileSize(shared, NULL) == sizeof(TouchInput)) {
        mapping = CreateFileMappingW(shared, NULL, PAGE_READONLY, 0, sizeof(TouchInput), NULL);
    }
    CloseHandle(shared);
    if (!mapping) return NULL;
    const volatile TouchInput *view = MapViewOfFile(mapping, FILE_MAP_READ, 0, 0, sizeof(TouchInput));
    CloseHandle(mapping);
    return view;
}

static BOOL sample(TouchInput *packet) {
    if (!input) {
        DWORD now = GetTickCount();
        if (next_open && (LONG)(now - next_open) < 0) return FALSE;
        next_open = now + 250;
        input = open_input();
        if (!input) return FALSE;
    }

    uint32_t first = input->sequence;
    if (first & 1) return FALSE;
    MemoryBarrier();
    packet->magic = input->magic;
    packet->gesture = input->gesture;
    packet->active = input->active;
    packet->x = input->x;
    packet->y = input->y;
    MemoryBarrier();
    return first == input->sequence && packet->magic == TOUCH_MAGIC;
}

__attribute__((used, noinline)) static void apply_drag(uint8_t *player) {
    TouchInput packet;
    if (player != GAME_PLAYER || !sample(&packet)) return;
    if (!packet.active || !isfinite(packet.x) || !isfinite(packet.y)) {
        was_active = FALSE;
        return;
    }

    BOOL same_gesture = was_active && last_gesture == packet.gesture;
    float dx = packet.x - (same_gesture ? last_x : 0.0f);
    float dy = packet.y - (same_gesture ? last_y : 0.0f);
    was_active = TRUE;
    last_gesture = packet.gesture;
    last_x = packet.x;
    last_y = packet.y;

    uint8_t *replay = REPLAY_MANAGER;
    if ((replay && *(int *)(replay + 0x10) == 1) || player[0] == 1 || player[0] == 2) return;

    BOOL focused = player[3] != 0;
    const uint8_t *speed = *(const uint8_t **)(player + (focused ? 0xe2a78 : 0xe2a74));
    if (!speed) return;
    float limit = *(const float *)(speed + (focused ? 0x28 : 0x24));
    if (!isfinite(limit) || limit <= 0.0f) return;
    float magnitude = sqrtf(dx * dx + dy * dy);
    if (magnitude > limit) {
        float ratio = limit / magnitude;
        dx *= ratio;
        dy *= ratio;
    }

    // The following stock instructions integrate velocity and clamp the player to the field.
    *(float *)(player + 0x3f8) = dx;
    *(float *)(player + 0x3fc) = dy;
}

__attribute__((naked)) static void movement_adapter(void) {
    __asm__ volatile(
        "pushfl\n\t"
        "pushal\n\t"
        "movl %esp, %ebx\n\t"
        "subl $512, %esp\n\t"
        "andl $-16, %esp\n\t"
        "fxsave (%esp)\n\t"
        "subl $12, %esp\n\t"
        "pushl -0x80(%ebp)\n\t"
        "call _apply_drag\n\t"
        "addl $16, %esp\n\t"
        "fxrstor (%esp)\n\t"
        "movl %ebx, %esp\n\t"
        "popal\n\t"
        "popfl\n\t"
        "movl -0x80(%ebp), %ecx\n\t"
        "addl $0x2b4, %ecx\n\t"
        "pushl $0x0044ba94\n\t"
        "ret\n\t"
    );
}

static void install_movement_adapter(void) {
    const uint8_t original[] = {0x8b, 0x4d, 0x80, 0x81, 0xc1, 0xb4, 0x02, 0x00, 0x00};
    if (GetModuleHandleW(NULL) != GAME_BASE) return;
    const IMAGE_DOS_HEADER *dos = (const IMAGE_DOS_HEADER *)GAME_BASE;
    const IMAGE_NT_HEADERS32 *image = (const IMAGE_NT_HEADERS32 *)((const uint8_t *)dos + dos->e_lfanew);
    if (image->OptionalHeader.SizeOfImage < 0x014b8a2cu) return;
    if (memcmp(MOVE_SITE, original, sizeof original)) return;

    uint8_t jump[sizeof original] = {0xe9, 0, 0, 0, 0, 0x90, 0x90, 0x90, 0x90};
    uint32_t relative = (uint32_t)(uintptr_t)movement_adapter - (uint32_t)(uintptr_t)(MOVE_SITE + 5);
    memcpy(jump + 1, &relative, sizeof relative);
    DWORD previous;
    if (!VirtualProtect(MOVE_SITE, sizeof jump, PAGE_EXECUTE_READWRITE, &previous)) return;
    memcpy(MOVE_SITE, jump, sizeof jump);
    FlushInstructionCache(GetCurrentProcess(), MOVE_SITE, sizeof jump);
    VirtualProtect(MOVE_SITE, sizeof jump, previous, &previous);
    OutputDebugStringA("TH08 touch: continuous movement adapter ready\n");
}

typedef HRESULT (WINAPI *DirectInputFactory)(HINSTANCE, DWORD, REFIID, LPVOID *, LPUNKNOWN);
static DirectInputFactory system_factory;
static INIT_ONCE initialize_once = INIT_ONCE_STATIC_INIT;

static BOOL CALLBACK initialize(PINIT_ONCE once, PVOID param, PVOID *context) {
    (void)once;
    (void)param;
    (void)context;
    wchar_t path[MAX_PATH];
    UINT length = GetSystemDirectoryW(path, MAX_PATH);
    if (!length || length + _countof(L"\\dinput8.dll") > MAX_PATH) return FALSE;
    wcscpy(path + length, L"\\dinput8.dll");
    HMODULE system_dinput = LoadLibraryW(path);
    if (!system_dinput) return FALSE;
    FARPROC symbol = GetProcAddress(system_dinput, "DirectInput8Create");
    _Static_assert(sizeof(symbol) == sizeof(system_factory), "DirectInput factory pointer size");
    memcpy(&system_factory, &symbol, sizeof system_factory);
    if (!system_factory || system_factory == DirectInput8Create) return FALSE;
    install_movement_adapter();
    return TRUE;
}

__declspec(dllexport) HRESULT WINAPI DirectInput8Create(HINSTANCE instance, DWORD version,
                                                        REFIID iid, LPVOID *object, LPUNKNOWN outer) {
    if (!InitOnceExecuteOnce(&initialize_once, initialize, NULL, NULL)) return E_FAIL;
    return system_factory(instance, version, iid, object, outer);
}
