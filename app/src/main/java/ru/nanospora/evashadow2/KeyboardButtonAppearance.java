package ru.nanospora.evashadow2;

import android.content.Context;
import android.content.SharedPreferences;

/** Style of the neighboring keyboard controls, independent of the Fairy glyph. */
final class KeyboardButtonAppearance {
    private static final String OPACITY="keyButtonOpacity", SHADE="keyButtonShade",
            MATTE="keyButtonMatte", SIZE="keyButtonSize";
    static final int MIN_OPACITY=35, MIN_SIZE=75, MAX_SIZE=130;
    record Settings(int opacity,int shade,int matte,int size) {
        Settings {
            opacity=clamp(opacity,MIN_OPACITY,100);
            shade=clamp(shade,0,100);
            matte=clamp(matte,0,100);
            size=clamp(size,MIN_SIZE,MAX_SIZE);
        }
        float alpha(){return opacity/100f;}
        float scale(){return size/100f;}
        int scaled(int dp){return Math.round(dp*scale());}
        int hit(){return Math.max(48,visualChip()+12);}
        int visualChip(){return scaled(36);}
        int tint(boolean night){
            int base=night?0xff594870:0xffa48dbd;
            float f=1f-shade/100f;
            return 0xff000000|(Math.round(((base>>16)&255)*f)<<16)|
                    (Math.round(((base>>8)&255)*f)<<8)|Math.round((base&255)*f);
        }
        DictationGlass chip(float density,boolean night,boolean selected){
            float inset=(hit()-visualChip())/2f;
            return new DictationGlass(density,18*scale(),tint(night),selected,inset,inset,matte);
        }
        DictationGlass pill(float density,boolean night){
            return new DictationGlass(density,17*scale(),tint(night),false,0,0,matte);
        }
    }
    private static int clamp(int n,int lo,int hi){return Math.max(lo,Math.min(hi,n));}
    static Settings defaults(){return new Settings(100,42,64,100);}
    private static int read(SharedPreferences p,String k,int d){
        try{return p.getInt(k,d);}catch(ClassCastException e){return d;}
    }
    static Settings load(Context c){
        var p=c.getSharedPreferences(DictationAppearance.PREFS,Context.MODE_PRIVATE);
        var d=DictationAppearance.factory(c).buttons();
        return new Settings(read(p,OPACITY,d.opacity()),read(p,SHADE,d.shade()),read(p,MATTE,d.matte()),read(p,SIZE,d.size()));
    }
    static boolean isKey(String k){return OPACITY.equals(k)||SHADE.equals(k)||MATTE.equals(k)||SIZE.equals(k);}
    static void put(SharedPreferences.Editor edit,Settings s){
        edit.putInt(OPACITY,s.opacity()).putInt(SHADE,s.shade()).putInt(MATTE,s.matte()).putInt(SIZE,s.size());
    }
}
