#pragma once
#include <stdint.h>
#include <stddef.h>

namespace cheats {
constexpr uint32_t kGuestImage = 0x7c000000, kGuestLimit = 0x7e000000;
constexpr uint32_t kHealthVtable = 0x7cde9080;
constexpr uint32_t kControllerVtable = 0x7ce6f348;
constexpr uint32_t kPlayerCount = 0x7d30d318, kPlayerControls = 0x7d30d31c, kEntities = 0x7d28348c;
inline bool Heap(uint32_t p, size_t n) {
    return p >= 0x01000000 && !(p & 3) && uint64_t(p) + n <= 0x80000000ull
            && !(p < kGuestLimit && uint64_t(p) + n > kGuestImage);
}
template<class Read> uint32_t Resolve(uint32_t handle, Read read) {
    if ((handle & 0xffff) == 0xffff) return 0;
    uint32_t table = 0, entry[2] = {};
    uint16_t identity = 0;
    if (!read(kEntities, &table, 4) || !Heap(table, 8)) return 0;
    uint32_t slot = table + (handle & 0xffff) * 8;
    if (slot < table || !Heap(slot, 8) || !read(slot, entry, 8)
            || uint16_t(entry[1]) != uint16_t(handle >> 16) || !Heap(entry[0], 0x5c)
            || !read(entry[0] + 0x58, &identity, 2) || identity != uint16_t(handle)) return 0;
    return entry[0];
}
template<class Read> bool PlayerEntity(uint32_t entity, Read read) {
    uint32_t count = 0, controls = 0, stack[5] = {};
    if (!entity || !read(kPlayerCount, &count, 4) || count == 0 || count > 4
            || !read(kPlayerControls, &controls, 4) || !Heap(controls, 0xe0)
            || !read(controls, stack, sizeof(stack)) || stack[4] == 0 || stack[4] > 4) return false;
    // Slot zero is the local player's control stack. Retained player entries remain valid in a vehicle.
    for (uint32_t i = 0; i < stack[4]; ++i) if (Resolve(stack[i], read) == entity) return true;
    return false;
}
template<class Read> bool PlayerHealth(uint32_t health, Read read) {
    uint32_t header[2] = {};
    return Heap(health, 0x28) && read(health, header, sizeof(header))
            && header[0] == kHealthVtable && PlayerEntity(header[1], read);
}
template<class Read> uint32_t SessionHealth(uint32_t cached, Read read) {
    if (PlayerHealth(cached,read)) return cached;
    uint32_t count=0,controls=0,stack[5]={};
    if(!read(kPlayerCount,&count,4) || count==0 || count>4
            || !read(kPlayerControls,&controls,4) || !Heap(controls,0xe0)
            || !read(controls,stack,sizeof(stack)) || stack[4]==0 || stack[4]>4) return 0;
    for(uint32_t i=0;i<stack[4];++i) {
        uint32_t entity=Resolve(stack[i],read);
        if(!entity)continue;
        // GameObject embeds BehaviourController at +0x20. Its pointer vector is +0x10..+0x14.
        uint32_t controller[6]={};
        if(!read(entity+0x20,controller,sizeof(controller)) || controller[0]!=kControllerVtable
                || controller[1]!=entity)continue;
        uint32_t begin=controller[4],end=controller[5];
        if(end<=begin || ((end-begin)&3) || end-begin>512*4 || !Heap(begin,end-begin))continue;
        for(uint32_t p=begin;p<end;p+=4) {
            uint32_t health=0,header[2]={};
            if(!read(p,&health,4) || !Heap(health,0x28) || !read(health,header,sizeof(header))
                    || header[0]!=kHealthVtable || header[1]!=entity)continue;
            // Recheck ownership and the vector after the copies: a level teardown can race a snapshot.
            uint32_t currentControls=0,currentRange[2]={};
            if(read(kPlayerControls,&currentControls,4) && currentControls==controls
                    && read(entity+0x30,currentRange,sizeof(currentRange))
                    && currentRange[0]==begin && currentRange[1]==end && PlayerHealth(health,read))return health;
        }
    }
    return 0;
}
// The two shipped CPU variants share this dispatch implementation. Decode the writable table slot;
// do not change executable pages or the RELRO recompiled table.
inline uintptr_t HashSlotAddress(uintptr_t lookup, const uint32_t* code) {
    uint32_t adrp = code[0x64 / 4], ldr = code[0x68 / 4];
    if ((adrp & 0x9f00001fu) != 0x90000009u || (ldr & 0xffc003ffu) != 0xf9400129u
            || code[0x5c / 4] != 0x1b087e68 || code[0x90 / 4] != 0xf9400500) return 0;
    int64_t imm = int64_t(((adrp >> 5) & 0x7ffff) << 2 | ((adrp >> 29) & 3));
    if (imm & (1 << 20)) imm -= (1 << 21);
    return ((lookup + 0x64) & ~uintptr_t(4095)) + imm * 4096 + ((ldr >> 10) & 4095) * 8;
}
inline uint32_t Hash(uint32_t va) { return (va * 2654435761u) >> 14; }
}
