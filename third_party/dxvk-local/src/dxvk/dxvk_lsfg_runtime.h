#pragma once

#include <cstdarg>
#include <cstdint>
#include <string>

#include "dxvk_device.h"
#ifndef VMA_STATIC_VULKAN_FUNCTIONS
#define VMA_STATIC_VULKAN_FUNCTIONS 0
#endif
#ifndef VMA_DYNAMIC_VULKAN_FUNCTIONS
#define VMA_DYNAMIC_VULKAN_FUNCTIONS 1
#endif
#include "vk_mem_alloc.h"

namespace gfx {

struct Image {
    VkImage image = VK_NULL_HANDLE;
    VmaAllocation alloc = nullptr;
    VkFormat format = VK_FORMAT_UNDEFINED;
    VkImageType type = VK_IMAGE_TYPE_2D;
    VkImageViewType viewType = VK_IMAGE_VIEW_TYPE_2D;
    uint32_t width = 0, height = 0, depth = 1, layers = 1, mips = 1;
    VkImageAspectFlags aspect = VK_IMAGE_ASPECT_COLOR_BIT;
    VkImageLayout layout = VK_IMAGE_LAYOUT_UNDEFINED;
};

struct Renderer {
    VkInstance instance = VK_NULL_HANDLE;
    VkPhysicalDevice pd = VK_NULL_HANDLE;
    VkDevice device = VK_NULL_HANDLE;
    dxvk::Rc<dxvk::vk::InstanceFn> vki;
    dxvk::Rc<dxvk::vk::DeviceFn> vkd;
    VmaAllocator vma = nullptr;
    VkPhysicalDeviceProperties props{};
    VkPhysicalDeviceFeatures features{};
    bool shaderFloat16 = false;
    VkPipelineCache pipelineCache = VK_NULL_HANDLE;
};

extern Renderer R;

bool create_image(
    Image& img, VkImageType type, VkImageViewType viewType, VkFormat format,
    uint32_t width, uint32_t height, uint32_t depth, uint32_t layers, uint32_t mips,
    VkImageUsageFlags usage, bool cube, bool isDepth, bool stencil, bool dedicated = false);
VkImageView make_view(
    Image& img, VkImageViewType type, uint32_t baseLayer, uint32_t layers,
    VkComponentMapping swizzle, VkImageAspectFlags aspect);

bool bind_device(dxvk::DxvkDevice* device);
void unbind_device();
std::string bind_error();
void log(const char* format, ...);
[[noreturn]] void fatal(const char* format, ...);
void check_vk(VkResult result, const char* expression, const char* file, int line);

} // namespace gfx

#define LOG(...) ::gfx::log(__VA_ARGS__)
#define VK_CHECK(expr) ::gfx::check_vk((expr), #expr, __FILE__, __LINE__)
