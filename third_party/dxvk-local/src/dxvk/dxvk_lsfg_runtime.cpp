#include "dxvk_lsfg_runtime.h"

#include <cstdio>
#include <mutex>

#include "lsfg.h"
#include "../util/log/log.h"
#include "../util/util_error.h"

#ifdef __ANDROID__
#include <jni.h>
#endif

namespace gfx {

Renderer R;

namespace {

std::mutex g_mutex;
std::string g_error;

void cleanup_allocator() {
    if (fg::loaded())
        fg::unload();
    if (R.vma)
        vmaDestroyAllocator(R.vma);
    R = Renderer{};
}

} // namespace

void log(const char* format, ...) {
    char message[2048];
    va_list args;
    va_start(args, format);
    std::vsnprintf(message, sizeof(message), format, args);
    va_end(args);
    dxvk::Logger::info(message);
}

[[noreturn]] void fatal(const char* format, ...) {
    char message[2048];
    va_list args;
    va_start(args, format);
    std::vsnprintf(message, sizeof(message), format, args);
    va_end(args);
    throw dxvk::DxvkError(message);
}

void check_vk(VkResult result, const char* expression, const char* file, int line) {
    if (result == VK_SUCCESS)
        return;
    throw dxvk::DxvkError(std::string("LSFG Vulkan call failed (") + std::to_string(result) + "): " +
                          expression + " at " + file + ":" + std::to_string(line));
}

bool bind_device(dxvk::DxvkDevice* device) {
    if (!device)
        return false;

    std::lock_guard<std::mutex> lock(g_mutex);
    if (R.vma && R.device == device->handle())
        return true;
    if (R.vma)
        cleanup_allocator();

    R.instance = device->instance()->handle();
    R.pd = device->adapter()->handle();
    R.device = device->handle();
    R.vki = device->instance()->vki();
    R.vkd = device->vkd();
    R.props = device->properties().core.properties;
    R.features = device->features().core.features;
    R.shaderFloat16 = false;
    R.pipelineCache = VK_NULL_HANDLE;

    VmaAllocatorCreateInfo info{};
    info.instance = R.instance;
    info.physicalDevice = R.pd;
    info.device = R.device;
    VmaVulkanFunctions functions{};
    functions.vkGetInstanceProcAddr = R.vki->getLoaderProc();
    functions.vkGetDeviceProcAddr = reinterpret_cast<PFN_vkGetDeviceProcAddr>(R.vki->sym("vkGetDeviceProcAddr"));
    info.pVulkanFunctions = &functions;
    info.vulkanApiVersion = VK_API_VERSION_1_1;
    VkResult result = vmaCreateAllocator(&info, &R.vma);
    if (result != VK_SUCCESS) {
        g_error = std::string("VMA allocator failed: ") + std::to_string(result);
        dxvk::Logger::err(g_error);
        R = Renderer{};
        return false;
    }

    g_error.clear();
    return true;
}

void unbind_device() {
    std::lock_guard<std::mutex> lock(g_mutex);
    cleanup_allocator();
    g_error.clear();
}

std::string bind_error() {
    std::lock_guard<std::mutex> lock(g_mutex);
    return g_error;
}

bool create_image(
    Image& img, VkImageType type, VkImageViewType viewType, VkFormat format,
    uint32_t width, uint32_t height, uint32_t depth, uint32_t layers, uint32_t mips,
    VkImageUsageFlags usage, bool cube, bool isDepth, bool stencil, bool dedicated) {
    if (!R.vma)
        return false;

    VkImageCreateInfo info{VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO};
    info.flags = cube ? VK_IMAGE_CREATE_CUBE_COMPATIBLE_BIT : 0;
    info.imageType = type;
    info.format = format;
    info.extent = {width, height, depth};
    info.mipLevels = mips;
    info.arrayLayers = layers;
    info.samples = VK_SAMPLE_COUNT_1_BIT;
    info.tiling = VK_IMAGE_TILING_OPTIMAL;
    info.usage = usage;
    info.sharingMode = VK_SHARING_MODE_EXCLUSIVE;
    info.initialLayout = VK_IMAGE_LAYOUT_UNDEFINED;

    VmaAllocationCreateInfo allocation{};
    allocation.usage = VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE;
    if (dedicated)
        allocation.flags |= VMA_ALLOCATION_CREATE_DEDICATED_MEMORY_BIT;

    VkResult result = vmaCreateImage(R.vma, &info, &allocation, &img.image, &img.alloc, nullptr);
    if (result != VK_SUCCESS)
        return false;

    img.format = format;
    img.type = type;
    img.viewType = viewType;
    img.width = width;
    img.height = height;
    img.depth = depth;
    img.layers = layers;
    img.mips = mips;
    img.aspect = isDepth ? (stencil ? VK_IMAGE_ASPECT_DEPTH_BIT | VK_IMAGE_ASPECT_STENCIL_BIT
                                    : VK_IMAGE_ASPECT_DEPTH_BIT)
                         : VK_IMAGE_ASPECT_COLOR_BIT;
    img.layout = VK_IMAGE_LAYOUT_GENERAL;
    return true;
}

VkImageView make_view(
    Image& img, VkImageViewType type, uint32_t baseLayer, uint32_t layers,
    VkComponentMapping swizzle, VkImageAspectFlags aspect) {
    VkImageViewCreateInfo info{VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO};
    info.image = img.image;
    info.viewType = type;
    info.format = img.format;
    info.components = swizzle;
    info.subresourceRange.aspectMask = aspect;
    info.subresourceRange.baseMipLevel = 0;
    info.subresourceRange.levelCount = img.mips;
    info.subresourceRange.baseArrayLayer = baseLayer;
    info.subresourceRange.layerCount = layers;

    VkImageView view = VK_NULL_HANDLE;
    VK_CHECK(R.vkd->vkCreateImageView(R.device, &info, nullptr, &view));
    return view;
}

} // namespace gfx

#ifdef __ANDROID__
namespace {
std::string read_jstring(JNIEnv* env, jstring value) {
    if (!value)
        return {};
    const char* chars = env->GetStringUTFChars(value, nullptr);
    if (!chars)
        return {};
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}
} // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_com_protore_game_TouchControls_nativeCheckLsfgDll(JNIEnv* env, jclass, jstring path) {
    const std::string error = gfx::fg::check_dll(read_jstring(env, path));
    return error.empty() ? nullptr : env->NewStringUTF(error.c_str());
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_protore_game_TouchControls_nativeLsfgDllTested(JNIEnv* env, jclass, jstring path) {
    bool tested = false;
    return gfx::fg::check_dll(read_jstring(env, path), &tested).empty() && tested;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_protore_game_TouchControls_nativeLsfgLoaded(JNIEnv*, jclass) {
    return gfx::fg::loaded();
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_protore_game_TouchControls_nativeLsfgError(JNIEnv* env, jclass) {
    const std::string error = gfx::bind_error();
    return env->NewStringUTF((error.empty() ? gfx::fg::last_error() : error).c_str());
}

extern "C" JNIEXPORT jfloat JNICALL
Java_com_protore_game_TouchControls_nativeLsfgGpuMs(JNIEnv*, jclass) {
    return gfx::fg::gpu_ms();
}
#endif
