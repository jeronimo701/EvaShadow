package ru.nanospora.evashadow2;

import java.util.Locale;

/** Conservative estimates for the CPU-only, short-context chat; never a benchmark. */
final class DeviceModelAdvice {
    static final long GIB=1024L*1024*1024;
    private static final long MIB=1024L*1024;
    record Profile(long total,long available,long disk,int cores,String chip,boolean low,boolean supported) {}

    static int recommended(Profile p,boolean hot,long[] downloads) {
        if(!p.supported || downloads.length!=5)return -1;
        // Display order: 350M, Qwen 0.8B, LFM 1.2B, Qwen 2B, Qwen 4B.
        int[] prefs=hot||p.low?new int[]{0}
            : strong(p)&&p.total>=7*GIB?new int[]{3,1,2,0}
            : p.cores>=6&&p.total>=5*GIB?new int[]{1,2,0}:new int[]{1,0};
        for(int i:prefs){
            if(fitsMemory(p,switch(i){case 0->0;case 1->4;case 2->1;default->3;})
                    &&(downloads[i]==0||p.disk>=downloads[i]+64*MIB))return i;
        }
        return -1; // 4B is always manually selectable but never the default.
    }

    // Catalog enum order: LFM350, LFM12, Qwen4B, Qwen2B, Qwen0.8B.
    static boolean fitsMemory(Profile p,int variant){
        if(!p.supported)return false;
        return switch(variant){
            case 0 -> p.total>=2*GIB && p.available>=600*MIB;
            case 1 -> !p.low && p.total>=4*GIB && p.available>=1300*MIB;
            case 2 -> !p.low && p.total>=10*GIB && p.available>=4400*MIB;
            case 3 -> !p.low && p.total>=6*GIB && p.available>=2300*MIB;
            case 4 -> !p.low && p.total>=3*GIB && p.available>=1100*MIB;
            default -> false;
        };
    }

    private static boolean strong(Profile p){
        if(p.cores<6 || p.chip==null)return false;
        var soc=p.chip.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]","");
        return soc.matches("SM8(450|475|550|650|750|850).*|MT(6983|6985|6989|6991|6993).*|S5E(9945|9955).*|SNAPDRAGON8(GEN[234]|ELITE).*");
    }
}
