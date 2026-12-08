package ru.nanospora.evashadow2;

public final class ShadowIdentityChecks {
    public static void main(String[] args) {
        check("".equals(ShadowIdentity.cleanNickname(null)), "null is unset");
        check("".equals(ShadowIdentity.cleanNickname("  ")), "blank is unset");
        check("Jeronimo701".equals(ShadowIdentity.cleanNickname("  Jeronimo701  ")), "trims nick");
        check("Дим".equals(ShadowIdentity.cleanNickname("Ди\u202Eм")), "strips bidi override");
        check("😺".repeat(30).equals(ShadowIdentity.cleanNickname("😺".repeat(31))),
            "caps at 30 Unicode code points without splitting emoji");
        check(!ShadowIdentity.Surface.FAIRY.key.equals(ShadowIdentity.Surface.OFFLINE_CHAT.key),
            "surface choices have independent keys");
        check(ShadowIdentity.Choice.parse(null) == ShadowIdentity.Choice.DEFAULT, "unset default");
        check(ShadowIdentity.Choice.parse("REMOVED") == ShadowIdentity.Choice.DEFAULT, "stale default");
        check(ShadowIdentity.Choice.parse("PORTRAIT") == ShadowIdentity.Choice.PORTRAIT, "valid avatar");
        System.out.println("9 identity checks passed");
    }

    private static void check(boolean valid, String label) {
        if (!valid) throw new AssertionError(label);
    }
}
