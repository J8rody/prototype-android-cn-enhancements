#include <dlfcn.h>
#include <pthread.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

#include <vulkan/vulkan.h>

namespace {

pthread_once_t g_once = PTHREAD_ONCE_INIT;
void* g_icd = nullptr;
PFN_vkGetInstanceProcAddr g_icd_get_instance_proc_addr = nullptr;

void WriteStatus(const char* text) {
    char line[512];
    int length = snprintf(line, sizeof(line), "vulkan-test: %s\n", text);
    if (length <= 0) return;
    size_t size = static_cast<size_t>(length);
    if (size >= sizeof(line)) size = sizeof(line) - 1;
    (void)write(STDOUT_FILENO, line, size);
}

void Initialize() {
    const char* path = getenv("PROTORE_VULKAN_ICD_PATH");
    if (!path || !*path) {
        WriteStatus("ICD path is missing");
        return;
    }

    g_icd = dlopen(path, RTLD_NOW | RTLD_LOCAL);
    if (!g_icd) {
        const char* error = dlerror();
        char message[512];
        snprintf(message, sizeof(message), "cannot load ICD (%s)", error ? error : "unknown loader error");
        WriteStatus(message);
        return;
    }

    using NegotiateFn = VkResult(VKAPI_PTR*)(uint32_t*);
    auto negotiate = reinterpret_cast<NegotiateFn>(dlsym(g_icd, "vk_icdNegotiateLoaderICDInterfaceVersion"));
    if (negotiate) {
        uint32_t interface_version = 7;
        VkResult result = negotiate(&interface_version);
        if (result != VK_SUCCESS) {
            char message[192];
            snprintf(message, sizeof(message), "ICD interface negotiation failed (%d)", int(result));
            WriteStatus(message);
            dlclose(g_icd);
            g_icd = nullptr;
            return;
        }
    }

    g_icd_get_instance_proc_addr = reinterpret_cast<PFN_vkGetInstanceProcAddr>(
            dlsym(g_icd, "vk_icdGetInstanceProcAddr"));
    if (!g_icd_get_instance_proc_addr) {
        g_icd_get_instance_proc_addr = reinterpret_cast<PFN_vkGetInstanceProcAddr>(
                dlsym(g_icd, "vkGetInstanceProcAddr"));
    }
    if (!g_icd_get_instance_proc_addr) {
        WriteStatus("ICD exports neither vk_icdGetInstanceProcAddr nor vkGetInstanceProcAddr");
        dlclose(g_icd);
        g_icd = nullptr;
        return;
    }

    const char* mode = getenv("PROTORE_VULKAN_TEST_MODE");
    const char* name = strrchr(path, '/');
    name = name ? name + 1 : path;
    char message[384];
    snprintf(message, sizeof(message), "loaded %s ICD bridge for %s",
             mode && *mode ? mode : "custom", name);
    WriteStatus(message);
}

}  // namespace

extern "C" __attribute__((visibility("default"))) PFN_vkVoidFunction VKAPI_CALL vkGetInstanceProcAddr(
        VkInstance instance, const char* name) {
    pthread_once(&g_once, Initialize);
    if (!g_icd_get_instance_proc_addr || !name) return nullptr;
    return g_icd_get_instance_proc_addr(instance, name);
}
