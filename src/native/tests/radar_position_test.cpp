#include "../radar_position.h"
#define radar radar_v060
#include "legacy_radar_v060.h"
#undef radar
extern "C" {int _fltused=0;}
namespace {
int checks=0,gets=0,sets=0,alias=0,missing=-1,failAt=-1,failures=0,ignoreAt=-1;
bool badRestore=false,quantize=false,failReadback=false;
double coords[8]={};
const char* roots[]={"_level0.mcAnchor.","_root.mcAnchor.","mcAnchor.","_level0.","_root.",""};
const char* leaves[]={"minimapHUD._x","minimapHUD._y","awarenessHUD._x","awarenessHUD._y","perceptionHUD._x","perceptionHUD._y","healthHUD._x","healthHUD._y"};
bool Eq(const char* a,const char* b){while(*a&&*a==*b){++a;++b;}return *a==*b;}
int Index(const char* path){for(int i=0;i<8;++i){char p[112];radar::Path(p,roots[alias],leaves[i]);if(Eq(path,p))return i;}return -1;}
bool Get(const char* path,double& value){
    ++gets;int i=Index(path);if(i<0||i==missing)return false;
    if(failReadback&&sets>0){failReadback=false;return false;}
    value=coords[i];return true;
}
bool Set(const char* path,double value){
    ++sets;int i=Index(path);if(i<0||i>=6)return false;
    if(i==failAt&&failures++==0)return false;
    if(badRestore&&failures>0)return false;
    if(i!=ignoreAt)coords[i]=quantize?double(int(value*20+.5))/20:value;
    return true;
}
void Reset(){
    const double original[]={169.45,592,266.1,533.15,101.8,463.25,82.85,47.25};
    for(int i=0;i<8;++i)coords[i]=original[i];
    gets=sets=0;alias=0;missing=failAt=ignoreAt=-1;failures=0;badRestore=quantize=failReadback=false;
}
bool Near(double a,double b){double d=a-b;return d>-1e-8&&d<1e-8;}
#define CHECK(c) do{++checks;if(!(c))return __LINE__;}while(0)
}
extern "C" void* memcpy(void* a,const void* b,size_t n){for(size_t i=0;i<n;++i)static_cast<uint8_t*>(a)[i]=static_cast<const uint8_t*>(b)[i];return a;}
extern "C" void* memset(void* a,int v,size_t n){for(size_t i=0;i<n;++i)static_cast<uint8_t*>(a)[i]=uint8_t(v);return a;}
extern "C" __declspec(dllexport) int getCheckCount(){return checks;}
extern "C" __declspec(dllexport) int computeTargets(int mode,const double* health,double* out){return radar::Compute(mode,health[0],health[1],out)?1:0;}
extern "C" __declspec(dllexport) int runTests(){
    checks=0;CHECK(radar::Mode(nullptr)==0);CHECK(radar::Mode("0")==0);CHECK(radar::Mode("1")==1);CHECK(radar::Mode("2")==2);
    const char* invalid[]={"3","11","1x","-1",""};for(const char* bad:invalid)CHECK(radar::Mode(bad)==0);
    Reset();CHECK(radar::Apply(0,Get,Set)==0);CHECK(gets==0&&sets==0);CHECK(radar::Apply(3,Get,Set)==0);CHECK(gets==0&&sets==0);
    // Reproduce v0.60's no-op when the radar exists but cross-movie globals are absent.
    Reset();CHECK(radar_v060::Apply(1,Get,Set)==-2);CHECK(sets==0&&Near(coords[1],592));
    CHECK(radar::Apply(1,Get,Set)==1);CHECK(Near(coords[1],240));
    for(int p=0;p<6;++p)for(int mode=1;mode<=2;++mode){
        Reset();alias=p;const char* root=nullptr;CHECK(radar::Apply(mode,Get,Set,&root)==1);CHECK(root&&Eq(root,roots[p]));
        CHECK(Near(coords[1],mode==1?240:149));CHECK(Near(coords[3]-coords[1],-58.85));CHECK(Near(coords[5]-coords[1],-128.75));
        CHECK(Near(coords[6],82.85)&&Near(coords[7],47.25));
        int before=sets;for(int i=0;i<20;++i)CHECK(radar::Apply(mode,Get,Set)==0);CHECK(sets==before);
        double savedX=coords[0],savedY=coords[1];coords[6]-=120;coords[7]-=35;
        CHECK(radar::Apply(mode,Get,Set)==1);CHECK(Near(coords[0],savedX+(mode==1?-120:120)));CHECK(Near(coords[1],savedY-35));
        CHECK(Near(coords[6],-37.15)&&Near(coords[7],12.25));
    }
    for(int i=0;i<8;++i){Reset();missing=i;CHECK(radar::Apply(2,Get,Set)==(i<6?-1:-2));CHECK(sets==0);}
    for(int i=0;i<8;++i){Reset();coords[i]=__builtin_nan("");CHECK(radar::Apply(1,Get,Set)==(i<6?-1:-2));CHECK(sets==0);}
    Reset();coords[6]=100001;CHECK(radar::Apply(2,Get,Set)==-2);CHECK(sets==0);
    Reset();failAt=3;double before[8];for(int i=0;i<8;++i)before[i]=coords[i];
    CHECK(radar::Apply(2,Get,Set)==-3);for(int i=0;i<8;++i)CHECK(coords[i]==before[i]);
    Reset();failAt=3;badRestore=true;CHECK(radar::Apply(2,Get,Set)==-4);
    Reset();ignoreAt=3;CHECK(radar::Apply(2,Get,Set)==-5);for(int i=0;i<8;++i)CHECK(coords[i]==before[i]);
    Reset();failReadback=true;CHECK(radar::Apply(2,Get,Set)==-5);for(int i=0;i<8;++i)CHECK(coords[i]==before[i]);
    for(int mode=1;mode<=2;++mode){Reset();quantize=true;CHECK(radar::Apply(mode,Get,Set)==1);int writes=sets;CHECK(radar::Apply(mode,Get,Set)==0);CHECK(sets==writes);}
    Reset();CHECK(radar::Apply(1,Get,Set)==1);CHECK(radar::Apply(2,Get,Set)==1);CHECK(Near(coords[1],149));CHECK(radar::Apply(1,Get,Set)==1);CHECK(Near(coords[1],240));
    double out[6]={};CHECK(!radar::Compute(0,82.85,47.25,out));CHECK(!radar::Compute(1,__builtin_inf(),47.25,out));
    return 0;
}
