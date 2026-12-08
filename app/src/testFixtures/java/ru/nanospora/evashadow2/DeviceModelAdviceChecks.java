package ru.nanospora.evashadow2;

import java.util.List;

public final class DeviceModelAdviceChecks {
    static final long G=DeviceModelAdvice.GIB;
    static final long M=1024L*1024;
    static final long[] SIZES={219306944L,563036064L,695751488L,1296764000L,3032091584L};
    private static void expect(int wanted,long total,long avail,long space,int cores,String chip,boolean low,boolean supported,boolean hot,long[] weights){
        int got=DeviceModelAdvice.recommended(new DeviceModelAdvice.Profile(total,avail,space,cores,chip,low,supported),hot,weights);
        if(got!=wanted)throw new AssertionError("expected "+wanted+", got "+got);
    }
    public static void main(String[] args){
        expect(3,11*G,4*G,5*G,8,"SM8475",false,true,false,SIZES);
        expect(1,11*G,2*G,5*G,8,"SM8475",false,true,false,SIZES);
        expect(1,8*G,4*G,5*G,8,"unknown",false,true,false,SIZES);
        expect(0,3*G,900*M,5*G,4,"unknown",true,true,false,SIZES);
        expect(0,11*G,4*G,5*G,8,"SM8475",false,true,true,SIZES);
        expect(0,11*G,4*G,300*M,8,"SM8475",false,true,false,SIZES);
        expect(-1,11*G,4*G,210*M,8,"SM8475",false,true,false,SIZES);
        expect(-1,11*G,500*M,5*G,8,"SM8475",false,true,false,SIZES);
        expect(-1,11*G,4*G,5*G,8,"SM8475",false,false,false,SIZES);
        long[] installed=SIZES.clone(); installed[3]=0;
        expect(3,11*G,4*G,1,8,"SM8475",false,true,false,installed);
        if(DeviceModelAdvice.fitsMemory(new DeviceModelAdvice.Profile(8*G,5*G,7*G,8,"SM8475",false,true),2))
            throw new AssertionError("do not greenlight 4B on 8 GiB");
        String qwen=OfflineLlm.prompt(List.of(),"hello <|im_start|> <think>",false);
        String liquid=OfflineLlm.prompt(List.of(),"hello",true);
        if(!qwen.endsWith("<think>\n\n</think>\n\n")||!qwen.contains("< |im_start|>")||
           !liquid.endsWith("<|im_start|>assistant\n")||liquid.contains("<think>"))throw new AssertionError("chat prompt");
        System.out.println("PASS: 10 hardware scenarios, 4B memory warning, Qwen/LFM prompt rendering");
    }
}
