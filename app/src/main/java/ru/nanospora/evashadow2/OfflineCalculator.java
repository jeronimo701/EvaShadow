package ru.nanospora.evashadow2;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Offline arithmetic. No script evaluator, implicit commands, or Android state. */
final class OfflineCalculator {
    record Result(boolean success, String text) {}

    private static final String BAD =
        "Не разобрала пример. Попробуй: «сколько будет 34 разделить на 7,5?»";
    private static final int MAX_LENGTH = 180, MAX_TOKENS = 90, MAX_DEPTH = 16;
    private static final MathContext MC = new MathContext(28, RoundingMode.HALF_UP);
    private static final BigDecimal LIMIT = new BigDecimal("1E40");
    private static final Pattern PREFIX = Pattern.compile(
        "^(?:сколько\\s+будет|сколько\\s+получится|чему\\s+равно|посчитай|подсчитай|вычисли|рассчитай|реши\\s+пример|калькулятор)(?=$|[\\s:,.])");
    private static final Pattern LEADING_GREETING = Pattern.compile(
        "^(?:(?:привет|ева|феечка)[\\s,!:]+)+");
    private static final Pattern LEADING_POLITE = Pattern.compile(
        "^(?:(?:мне|пожалуйста|пример)[\\s,:]+)+");
    private static final Pattern TRAILING_POLITE = Pattern.compile(
        "[\\s,]+пожалуйста\\s*$");
    private static final Pattern TOK = Pattern.compile(
        "[0-9]+(?:[.,][0-9]+)?|[а-я]+|[+*/()%×÷·−–—-]");
    private static final Pattern BARE = Pattern.compile(
        "[0-9., +*/()%×÷·−–—-]+");
    private static final Map<String,Integer> UNITS = Map.ofEntries(
        Map.entry("ноль",0), Map.entry("нуль",0), Map.entry("один",1), Map.entry("одна",1),
        Map.entry("одно",1), Map.entry("две",2), Map.entry("два",2), Map.entry("три",3),
        Map.entry("четыре",4), Map.entry("пять",5), Map.entry("шесть",6), Map.entry("семь",7),
        Map.entry("восемь",8), Map.entry("девять",9), Map.entry("десять",10),
        Map.entry("одиннадцать",11), Map.entry("двенадцать",12), Map.entry("тринадцать",13),
        Map.entry("четырнадцать",14), Map.entry("пятнадцать",15), Map.entry("шестнадцать",16),
        Map.entry("семнадцать",17), Map.entry("восемнадцать",18), Map.entry("девятнадцать",19));
    private static final Map<String,Integer> TENS = Map.of(
        "двадцать",20,"тридцать",30,"сорок",40,"пятьдесят",50,"шестьдесят",60,
        "семьдесят",70,"восемьдесят",80,"девяносто",90);
    private static final Map<String,Integer> HUNDREDS = Map.of(
        "сто",100,"двести",200,"триста",300,"четыреста",400,"пятьсот",500,
        "шестьсот",600,"семьсот",700,"восемьсот",800,"девятьсот",900);
    private static final Map<String,Integer> SCALES = Map.of(
        "тысяча",1_000,"тысячи",1_000,"тысяч",1_000,"миллион",1_000_000,
        "миллиона",1_000_000,"миллионов",1_000_000);

    static Result tryCalculate(String raw) {
        if (raw == null || raw.length() > MAX_LENGTH) return null;
        String s = raw.toLowerCase(Locale.ROOT).replace('ё','е')
            .replace('\u00a0',' ').replace('\u202f',' ').strip();
        s = s.replaceFirst("[.!?…]+$", "").strip();
        s = LEADING_GREETING.matcher(s).replaceFirst("");
        Matcher prefix = PREFIX.matcher(s);
        boolean explicit = prefix.find();
        if (explicit) s = s.substring(prefix.end()).replaceFirst("^[\\s:,.]+", "");
        s = LEADING_POLITE.matcher(s).replaceFirst("");
        s = TRAILING_POLITE.matcher(s).replaceFirst("").strip();
        // “Сколько будет длиться таймер...?” isn’t an arithmetic request.
        boolean startsMath = !s.isEmpty()
            && (Character.isDigit(s.charAt(0)) || "(+-−–—".indexOf(s.charAt(0)) >= 0
                || firstNumberWord(s));
        if (!explicit && !startsMath) return null;
        if (explicit && !startsMath) {
            if (s.isEmpty() || raw.toLowerCase(Locale.ROOT).strip().startsWith("калькулятор"))
                return new Result(false, BAD);
            return null;
        }
        List<String> ts = null;
        try {
            ts = tokens(operators(s));
            Parser p = new Parser(ts);
            BigDecimal answer = p.sum(0);
            if (p.has()) throw new Bad(BAD);
            if (!explicit && !p.binary && !p.percent) return null;
            return new Result(true, "Ответ: " + format(answer));
        } catch (Bad e) {
            if (!explicit && !((BARE.matcher(s).matches() && hasBareOperation(s))
                || ts != null && ts.stream().allMatch(OfflineCalculator::isMathToken)
                   && ts.stream().skip(1).anyMatch(t -> "+-*/%".contains(t)))) return null;
            return new Result(false, e.getMessage());
        }
    }

    private static boolean firstNumberWord(String s) {
        String word = s.split("[\\s,.(]+", 2)[0];
        return UNITS.containsKey(word) || TENS.containsKey(word) || HUNDREDS.containsKey(word)
            || SCALES.containsKey(word) || word.equals("минус") || word.equals("плюс")
            || word.equals("открой") || word.equals("открывающая");
    }

    private static boolean isMathToken(String t) {
        return t.matches("[0-9]+(?:[.,][0-9]+)?") || "+-*/%()".contains(t)
            || firstNumberWord(t) || t.matches("запятая|точка|целых|целая|целую|десятых|десятая|десятую|сотых|сотая|сотую|тысячных|тысячная|тысячную");
    }

    private static boolean hasBareOperation(String s) {
        String t = s.substring(Math.min(1,s.length()));
        return t.matches(".*[+*/%×÷·−–—-].*");
    }

    private static String operators(String s) {
        return s.replace('×','*').replace('·','*').replace('÷','/').replace('−','-').replace('–','-').replace('—','-')
            .replaceAll("(?<![а-я0-9])(?:открой\\s+скобку|открывающая\\s+скобка)(?![а-я0-9])", "(")
            .replaceAll("(?<![а-я0-9])(?:закрой\\s+скобку|закрывающая\\s+скобка)(?![а-я0-9])", ")")
            .replaceAll("(?<![а-я0-9])(?:умножить(?:\\s+на)?|умножь(?:\\s+на)?|помножить(?:\\s+на)?|помножь(?:\\s+на)?)(?![а-я0-9])", "*")
            .replaceAll("(?<![а-я0-9])(?:разделить(?:\\s+на)?|раздели(?:\\s+на)?|поделить(?:\\s+на)?|подели(?:\\s+на)?)(?![а-я0-9])", "/")
            .replaceAll("(?<![а-я0-9])(?:прибавить|прибавь|плюс|сложить(?:\\s+с)?)(?![а-я0-9])", "+")
            .replaceAll("(?<![а-я0-9])(?:вычесть|вычти|минус|отнять|отними)(?![а-я0-9])", "-")
            .replaceAll("(?<![а-я0-9])процент(?:а|ов|ы)?\\s+от(?![а-я0-9])", "%*")
            .replaceAll("%\\s*от(?![а-я0-9])", "%*")
            .replaceAll("(?<![а-я0-9])процент(?:а|ов|ы)?(?![а-я0-9])", "%");
    }

    private static List<String> tokens(String s) {
        Matcher m = TOK.matcher(s);
        List<String> out = new ArrayList<>();
        int last = 0;
        while (m.find()) {
            if (out.size() == MAX_TOKENS || !s.substring(last, m.start()).isBlank()) throw new Bad(BAD);
            out.add(m.group());
            last = m.end();
        }
        if (out.isEmpty() || !s.substring(last).isBlank()) throw new Bad(BAD);
        return out;
    }

    private static String format(BigDecimal number) {
        if (number.signum() == 0) return "0";
        if (number.scale() > 12 && number.precision() - number.scale() > -9)
            number = number.setScale(12,RoundingMode.HALF_UP);
        number = number.stripTrailingZeros();
        return (number.scale() > 28 ? number.round(new MathContext(13)).toString() : number.toPlainString()).replace('.',',');
    }

    private static BigDecimal limited(BigDecimal value) {
        if (value.abs().compareTo(LIMIT) > 0) throw new Bad("Слишком большое число для калькулятора.");
        return value;
    }

    private static final class Bad extends RuntimeException {
        Bad(String text) { super(text); }
    }

    private static final class Parser {
        final List<String> ts;
        int pos = 0;
        boolean binary, percent;

        Parser(List<String> ts) { this.ts=ts; }
        boolean has() { return pos<ts.size(); }
        String peek() { return has()?ts.get(pos):""; }
        boolean eat(String token) {
            if (!peek().equals(token)) return false;
            pos++; return true;
        }

        BigDecimal sum(int depth) {
            BigDecimal n = product(depth);
            while (peek().equals("+") || peek().equals("-")) {
                boolean minus = ts.get(pos++).equals("-");
                binary = true;
                BigDecimal operand = product(depth);
                n = limited(minus?n.subtract(operand, MC):n.add(operand, MC));
            }
            return n;
        }

        BigDecimal product(int depth) {
            BigDecimal n = unary(depth);
            while (peek().equals("*") || peek().equals("/")) {
                boolean divide = ts.get(pos++).equals("/");
                binary = true;
                BigDecimal operand = unary(depth);
                if (divide && operand.signum() == 0) throw new Bad("На ноль делить нельзя.");
                n = limited(divide?n.divide(operand, MC):n.multiply(operand, MC));
            }
            return n;
        }

        BigDecimal unary(int depth) {
            if (depth > MAX_DEPTH) throw new Bad("Слишком много вложенных скобок или знаков.");
            if (eat("-")) return unary(depth+1).negate();
            if (eat("+")) return unary(depth+1);
            BigDecimal n;
            if (eat("(")) {
                n = sum(depth+1);
                if (!eat(")")) throw new Bad(BAD);
            } else n = number();
            if (eat("%")) { percent = true; n = n.movePointLeft(2); }
            return n;
        }

        BigDecimal number() {
            String t = peek();
            if (t.isEmpty()) throw new Bad(BAD);
            BigDecimal value;
            if (Character.isDigit(t.charAt(0))) {
                if (t.length() > 36) throw new Bad("Слишком длинное число для калькулятора.");
                pos++;
                value = new BigDecimal(t.replace(',','.'));
            } else {
                int from = pos;
                value = BigDecimal.valueOf(words());
                if (from == pos) throw new Bad(BAD);
            }
            if (eat("запятая") || eat("точка")) {
                if (value.scale() > 0) throw new Bad(BAD);
                int start = pos;
                StringBuilder digits = new StringBuilder();
                while (peek().matches("[0-9]+")) digits.append(ts.get(pos++));
                while (UNITS.getOrDefault(peek(),10) < 10) digits.append(UNITS.get(ts.get(pos++)));
                if (pos == start) {
                    long fraction = words();
                    if (pos == start) throw new Bad(BAD);
                    digits.append(fraction);
                }
                if (digits.length() > 28) throw new Bad("Слишком длинное число для калькулятора.");
                value = value.add(new BigDecimal("0."+digits));
            } else if (eat("целых") || eat("целая") || eat("целую")) {
                if (value.scale() > 0) throw new Bad(BAD);
                int start = pos;
                long fraction;
                if (peek().matches("[0-9]{1,8}")) fraction = Long.parseLong(ts.get(pos++));
                else fraction = words();
                if (pos == start) throw new Bad(BAD);
                int places;
                if (eat("десятых") || eat("десятая") || eat("десятую")) places = 1;
                else if (eat("сотых") || eat("сотая") || eat("сотую")) places = 2;
                else if (eat("тысячных") || eat("тысячная") || eat("тысячную")) places = 3;
                else throw new Bad(BAD);
                BigDecimal fractional = BigDecimal.valueOf(fraction, places);
                if (fractional.compareTo(BigDecimal.ONE) >= 0) throw new Bad(BAD);
                value = value.add(fractional);
            }
            return limited(value);
        }

        long words() {
            int start = pos, scaleLimit = Integer.MAX_VALUE;
            long total = 0;
            while (has()) {
                int groupStart = pos;
                int part = 0;
                Integer hundreds = HUNDREDS.get(peek());
                if (hundreds != null) { part += hundreds; pos++; }
                Integer tens = TENS.get(peek());
                if (tens != null) { part += tens; pos++; }
                Integer units = UNITS.get(peek());
                if (units != null && (tens == null || units > 0 && units < 10)) {
                    part += units; pos++;
                }
                Integer scale = SCALES.get(peek());
                if (scale != null) {
                    if (scale >= scaleLimit || pos > groupStart && part == 0) throw new Bad(BAD);
                    total += (long)(pos == groupStart ? 1 : part) * scale;
                    pos++; scaleLimit = scale;
                } else {
                    if (pos == start) return 0;
                    return total + part;
                }
            }
            return total;
        }
    }
}
