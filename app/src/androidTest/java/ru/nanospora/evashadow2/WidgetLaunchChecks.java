package ru.nanospora.evashadow2;

final class WidgetLaunchChecks {
    public static void main(String[] args){run();System.out.println("WidgetLaunchChecks passed");}

    static void run(){
        var assistant=WidgetLaunchGate.Mode.ASSISTANT;
        var dictation=WidgetLaunchGate.Mode.DICTATION;
        String one=WidgetLaunchGate.issue(assistant,100);
        eq(WidgetLaunchGate.consume("forged",101),null);
        eq(WidgetLaunchGate.consume(one,101).mode(),assistant);
        eq(WidgetLaunchGate.consume(one,102),null);
        String stale=WidgetLaunchGate.issue(assistant,120);
        eq(WidgetLaunchGate.consume(stale,WidgetLaunchGate.MAX_AGE_MS+121),null);
        String prior=WidgetLaunchGate.issue(assistant,150);
        String latest=WidgetLaunchGate.issue(dictation,151);
        eq(WidgetLaunchGate.consume(prior,152),null);
        var verified=WidgetLaunchGate.consume(latest,152);
        eq(verified.mode(),dictation);
        eq(verified.fresh(151+WidgetLaunchGate.MAX_AGE_MS),true);
        eq(verified.fresh(152+WidgetLaunchGate.MAX_AGE_MS),false);
        eq(verified.fresh(149),false);
    }

    private static void eq(Object a,Object b){
        if(!java.util.Objects.equals(a,b))throw new AssertionError(a+" != "+b);
    }
}