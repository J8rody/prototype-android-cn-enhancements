#pragma once
#include <stddef.h>
#include <stdint.h>
namespace radar {
constexpr uint32_t kAdvance=0x7c9f35e0,kGetVariable=0x7c9ee2c0,kSetVariable=0x7c9f43b0;
constexpr uint32_t kMovieRootTable=0x7ce936e4;
struct NumberValue {uint32_t type=3,pad=0;double number=0;};
static_assert(sizeof(NumberValue)==16&&offsetof(NumberValue,number)==8,"original GFxValue number ABI");
inline bool Finite(double v,double limit=100000.0){return __builtin_isfinite(v)&&v>=-limit&&v<=limit;}
inline int Mode(const char* value){return value&&value[0]>='1'&&value[0]<='2'&&value[1]==0?value[0]-'0':0;}
inline bool Near(double a,double b){double d=a-b;return d>=-0.06&&d<=0.06;}
// ScreenInfo has symmetric min/max around 1280x720. healthHUD at (82.85,47.25) is MIN/MIN.
// Its live delta is the left/top safe-area translation; right uses negative X translation.
inline bool Compute(int mode,double healthX,double healthY,double out[6]) {
    if((mode!=1&&mode!=2)||!Finite(healthX)||!Finite(healthY))return false;
    const double left[6]={169.45,240.0,266.1,181.15,101.8,111.25};
    const double right[6]={1113.750537109375,149.0,1210.400537109375,90.15,1046.100537109375,20.25};
    const double* positions=mode==1?left:right;
    double shiftX=healthX-82.85,shiftY=healthY-47.25;
    if(mode==2)shiftX=-shiftX;
    for(int i=0;i<3;++i){out[2*i]=positions[2*i]+shiftX;out[2*i+1]=positions[2*i+1]+shiftY;}
    return true;
}
inline void Path(char out[112],const char* root,const char* leaf) {
    size_t n=0;while(*root)out[n++]=*root++;while(*leaf)out[n++]=*leaf++;out[n]=0;
}
template<class Get,class Set> int Apply(int mode,Get get,Set set,const char** matchedRoot=nullptr) {
    if(matchedRoot)*matchedRoot=nullptr;
    if(mode!=1&&mode!=2)return 0;
    const char* roots[]={"_level0.mcAnchor.","_root.mcAnchor.","mcAnchor.","_level0.","_root.",""};
    const char* leaves[]={"minimapHUD._x","minimapHUD._y","awarenessHUD._x","awarenessHUD._y","perceptionHUD._x","perceptionHUD._y","healthHUD._x","healthHUD._y"};
    double before[8]={};const char* root=nullptr;bool incomplete=false;
    for(const char* candidate:roots) {
        bool ok=true;
        for(int i=0;i<8;++i) {
            char path[112];Path(path,candidate,leaves[i]);
            if(!get(path,before[i])||!Finite(before[i])){if(i>=6)incomplete=true;ok=false;break;}
        }
        if(ok){root=candidate;break;}
    }
    if(!root)return incomplete?-2:-1;
    if(matchedRoot)*matchedRoot=root;
    double target[6]={};if(!Compute(mode,before[6],before[7],target))return -2;
    bool changed[6]={};int writes=0;
    auto rollback=[&](int last) {
        bool restored=true;
        for(int j=last;j>=0;--j)if(changed[j]){char path[112];Path(path,root,leaves[j]);restored=set(path,before[j])&&restored;}
        return restored;
    };
    for(int i=0;i<6;++i) {
        if(Near(before[i],target[i]))continue;
        char path[112];Path(path,root,leaves[i]);changed[i]=true;
        if(!set(path,target[i]))return rollback(i)?-3:-4;
        double actual=0;
        if(!get(path,actual)||!Finite(actual)||!Near(actual,target[i]))return rollback(i)?-5:-4;
        ++writes;
    }
    return writes?1:0;
}
}
