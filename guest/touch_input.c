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
#define TOUCH_RELEASE_MAGIC 0x38525443u
#define TOUCH_DRAIN_MAGIC 0x38445443u
#define GAME_BASE ((HMODULE)0x00400000u)
#define MOVE_SITE ((uint8_t*)0x0044ba8bu)
#define D3D8_FACTORY_SLOT ((D3D8Factory volatile *)0x004b4278u)
#define GAME_PLAYER ((uint8_t*)0x017d5ef8u)
#define REPLAY_MANAGER (*(uint8_t* volatile*)0x018b8a28u)

typedef struct {
    uint32_t magic;
    uint32_t epoch;
    uint32_t active;
    float x;
    float y;
} TouchInput;

typedef struct {
    uint32_t sequence;
    TouchInput motion;
} TouchPacket;

_Static_assert(sizeof(TouchPacket) == 24, "Touch input file format");

static const volatile TouchPacket *input;
static DWORD next_input_open;
static volatile uint32_t *stage;
static DWORD next_stage_open;
static uint32_t last_epoch;
static float last_x;
static float last_y;
static float pending_x;
static float pending_y;
static BOOL has_origin;

static BOOL game_file(wchar_t path[MAX_PATH], const wchar_t *name) {
    DWORD length = GetModuleFileNameW(NULL, path, MAX_PATH);
    if (!length || length == MAX_PATH) return FALSE;
    wchar_t *file = wcsrchr(path, L'\\');
    if (!file || (size_t)(file - path) + 1 + wcslen(name) >= MAX_PATH) return FALSE;
    wcscpy(file + 1, name);
    return TRUE;
}

static void *map_shared(const wchar_t *name, DWORD size, BOOL writable) {
    wchar_t path[MAX_PATH];
    if (!game_file(path, name)) return NULL;
    HANDLE shared = CreateFileW(path, GENERIC_READ | (writable ? GENERIC_WRITE : 0), FILE_SHARE_READ | FILE_SHARE_WRITE,
                                NULL, OPEN_EXISTING, FILE_ATTRIBUTE_NORMAL, NULL);
    if (shared == INVALID_HANDLE_VALUE) return NULL;
    HANDLE mapping = NULL;
    if (GetFileSize(shared, NULL) == size) {
        mapping = CreateFileMappingW(shared, NULL, writable ? PAGE_READWRITE : PAGE_READONLY, 0, size, NULL);
    }
    CloseHandle(shared);
    if (!mapping) return NULL;
    void *view = MapViewOfFile(mapping, writable ? FILE_MAP_WRITE : FILE_MAP_READ, 0, 0, size);
    CloseHandle(mapping);
    return view;
}

static BOOL time_to_retry(DWORD *next_open) {
    DWORD now = GetTickCount();
    if (*next_open && (LONG)(now - *next_open) < 0) return FALSE;
    *next_open = now + 250;
    return TRUE;
}

static void publish_stage_frame(BOOL live) {
    if (!stage && time_to_retry(&next_stage_open)) {
        stage = map_shared(L".th08-stage", sizeof(uint32_t), TRUE);
    }
    if (stage) {
        uint32_t frame = *stage;
        *stage = !live ? 0 : frame == UINT32_MAX ? 1 : frame + 1;
    }
}

static BOOL sample(TouchInput *packet) {
    if (!input && time_to_retry(&next_input_open)) {
        input = map_shared(L".th08-touch", sizeof(TouchPacket), FALSE);
    }
    if (!input) return FALSE;

    uint32_t first = input->sequence;
    if (first & 1) return FALSE;
    MemoryBarrier();
    *packet = input->motion;
    MemoryBarrier();
    return first == input->sequence &&
           (packet->magic == TOUCH_MAGIC || packet->magic == TOUCH_RELEASE_MAGIC || packet->magic == TOUCH_DRAIN_MAGIC);
}

__attribute__((used, noinline)) static void apply_drag(uint8_t *player) {
    if (player != GAME_PLAYER) return;

    uint8_t *replay = REPLAY_MANAGER;
    BOOL live = (!replay || *(const int *)(replay + 0x10) != 1) && !*(const uint8_t *)0x0160f534u;
    publish_stage_frame(live);

    TouchInput packet;
    if (!sample(&packet)) return;
    BOOL motion = packet.active || packet.magic != TOUCH_MAGIC;
    if (!motion || !isfinite(packet.x) || !isfinite(packet.y)) {
        has_origin = FALSE;
        pending_x = pending_y = 0.0f;
        return;
    }

    BOOL same_epoch = has_origin && last_epoch == packet.epoch;
    if (!same_epoch) pending_x = pending_y = 0.0f;
    pending_x += packet.x - (same_epoch ? last_x : 0.0f);
    pending_y += packet.y - (same_epoch ? last_y : 0.0f);
    has_origin = TRUE;
    last_epoch = packet.epoch;
    last_x = packet.x;
    last_y = packet.y;

    if (!live || player[0] == 1 || player[0] == 2) {
        pending_x = pending_y = 0.0f;
        return;
    }

    float magnitude = hypotf(pending_x, pending_y);
    if (magnitude == 0.0f) return;

    const uint8_t *normal = *(const uint8_t **)(player + 0xe2a74);
    float speed = normal ? *(const float *)(normal + 0x24) : 0.0f;
    float focus_ratio = 1.0f;
    if (player[3] && isfinite(speed) && speed > 0.0f) {
        const uint8_t *focused = *(const uint8_t **)(player + 0xe2a78);
        focus_ratio = focused ? *(const float *)(focused + 0x28) / speed : 0.0f;
    }
    if (!isfinite(magnitude) || !isfinite(speed) || speed <= 0.0f || !isfinite(focus_ratio) || focus_ratio <= 0.0f) {
        pending_x = pending_y = 0.0f;
        return;
    }

    // Spend one frame of screen-relative travel. Focus changes the world distance, not the amount spent.
    float scale = magnitude > speed ? speed / magnitude : 1.0f;
    float dx = pending_x * scale;
    float dy = pending_y * scale;
    pending_x -= dx;
    pending_y -= dy;

    // The following stock instructions integrate velocity and clamp the player to the field.
    *(float *)(player + 0x3f8) = dx * focus_ratio * *(const float *)(player + 0x404);
    *(float *)(player + 0x3fc) = dy * focus_ratio * *(const float *)(player + 0x408);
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

static BOOL is_supported_game(void) {
    const uint8_t original[] = {0x8b, 0x4d, 0x80, 0x81, 0xc1, 0xb4, 0x02, 0x00, 0x00};
    if (GetModuleHandleW(NULL) != GAME_BASE) return FALSE;
    const IMAGE_DOS_HEADER *dos = (const IMAGE_DOS_HEADER *)GAME_BASE;
    const IMAGE_NT_HEADERS32 *image = (const IMAGE_NT_HEADERS32 *)((const uint8_t *)dos + dos->e_lfanew);
    return image->OptionalHeader.SizeOfImage >= 0x014b8a2cu && !memcmp(MOVE_SITE, original, sizeof original);
}

static void install_movement_adapter(void) {
    if (!is_supported_game()) return;

    uint8_t jump[] = {0xe9, 0, 0, 0, 0, 0x90, 0x90, 0x90, 0x90};
    uint32_t relative = (uint32_t)(uintptr_t)movement_adapter - (uint32_t)(uintptr_t)(MOVE_SITE + 5);
    memcpy(jump + 1, &relative, sizeof relative);
    DWORD previous;
    if (!VirtualProtect(MOVE_SITE, sizeof jump, PAGE_EXECUTE_READWRITE, &previous)) return;
    memcpy(MOVE_SITE, jump, sizeof jump);
    FlushInstructionCache(GetCurrentProcess(), MOVE_SITE, sizeof jump);
    VirtualProtect(MOVE_SITE, sizeof jump, previous, &previous);
    OutputDebugStringA("TH08 touch: continuous movement adapter ready\n");
}

typedef void *(WINAPI *D3D8Factory)(UINT);
static D3D8Factory system_d3d_factory;

static BOOL set_d3d_factory(D3D8Factory factory) {
    DWORD previous;
    if (!VirtualProtect((void *)D3D8_FACTORY_SLOT, sizeof factory, PAGE_READWRITE, &previous)) return FALSE;
    *D3D8_FACTORY_SLOT = factory;
    VirtualProtect((void *)D3D8_FACTORY_SLOT, sizeof factory, previous, &previous);
    return TRUE;
}

static void *WINAPI start_d3d8(UINT sdk_version) {
    // HFR takes the game's D3D8 import, so restore the original before starting it.
    if (!set_d3d_factory(system_d3d_factory)) return system_d3d_factory(sdk_version);
    wchar_t path[MAX_PATH];
    if (game_file(path, L"touhou_hfr.ini") && GetFileAttributesW(path) != INVALID_FILE_ATTRIBUTES &&
        game_file(path, L"touhou_hfr.dll")) {
        HMODULE hfr = LoadLibraryExW(path, NULL, LOAD_WITH_ALTERED_SEARCH_PATH);
        if (!hfr) OutputDebugStringA("TH08 touch: Touhou HFR failed to load\n");
    }
    return (*D3D8_FACTORY_SLOT)(sdk_version);
}

BOOL WINAPI DllMain(HINSTANCE instance, DWORD reason, LPVOID reserved) {
    (void)reserved;
    if (reason == DLL_PROCESS_ATTACH && is_supported_game()) {
        // The game creates D3D8 before DirectInput. Defer LoadLibrary until the factory call.
        const uint8_t thunk[] = {0xff, 0x25, 0x78, 0x42, 0x4b, 0x00};
        wchar_t path[MAX_PATH];
        if (!memcmp((const void *)0x00476cecu, thunk, sizeof thunk) &&
            game_file(path, L"touhou_hfr.dll") && GetFileAttributesW(path) != INVALID_FILE_ATTRIBUTES) {
            system_d3d_factory = *D3D8_FACTORY_SLOT;
            if (system_d3d_factory) set_d3d_factory(start_d3d8);
        }
        DisableThreadLibraryCalls(instance);
    }
    return TRUE;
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
