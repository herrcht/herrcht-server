package io.github.herrcht.apps.status.domain;

import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public enum SupportedLanguage {
    AA("aa"), AB("ab"), AE("ae"), AF("af"), AK("ak"), AM("am"), AN("an"), AR("ar"),
    AS("as"), AV("av"), AY("ay"), AZ("az"), BA("ba"), BE("be"), BG("bg"), BH("bh"),
    BI("bi"), BM("bm"), BN("bn"), BO("bo"), BR("br"), BS("bs"), CA("ca"), CE("ce"),
    CH("ch"), CO("co"), CR("cr"), CS("cs"), CU("cu"), CV("cv"), CY("cy"), DA("da"),
    DE("de"), DV("dv"), DZ("dz"), EE("ee"), EL("el"), EN("en"), EO("eo"), ES("es"),
    ET("et"), EU("eu"), FA("fa"), FF("ff"), FI("fi"), FJ("fj"), FO("fo"), FR("fr"),
    FY("fy"), GA("ga"), GD("gd"), GL("gl"), GN("gn"), GU("gu"), GV("gv"), HA("ha"),
    HE("he"), HI("hi"), HO("ho"), HR("hr"), HT("ht"), HU("hu"), HY("hy"), HZ("hz"),
    IA("ia"), ID("id"), IE("ie"), IG("ig"), II("ii"), IK("ik"), IO("io"), IS("is"),
    IT("it"), IU("iu"), JA("ja"), JV("jv"), KA("ka"), KG("kg"), KI("ki"), KJ("kj"),
    KK("kk"), KL("kl"), KM("km"), KN("kn"), KO("ko"), KR("kr"), KS("ks"), KU("ku"),
    KV("kv"), KW("kw"), KY("ky"), LA("la"), LB("lb"), LG("lg"), LI("li"), LN("ln"),
    LO("lo"), LT("lt"), LU("lu"), LV("lv"), MG("mg"), MH("mh"), MI("mi"), MK("mk"),
    ML("ml"), MN("mn"), MR("mr"), MS("ms"), MT("mt"), MY("my"), NA("na"), NB("nb"),
    ND("nd"), NE("ne"), NG("ng"), NL("nl"), NN("nn"), NO("no"), NR("nr"), NV("nv"),
    NY("ny"), OC("oc"), OJ("oj"), OM("om"), OR("or"), OS("os"), PA("pa"), PI("pi"),
    PL("pl"), PS("ps"), PT("pt"), QU("qu"), RM("rm"), RN("rn"), RO("ro"), RU("ru"),
    RW("rw"), SA("sa"), SC("sc"), SD("sd"), SE("se"), SG("sg"), SI("si"), SK("sk"),
    SL("sl"), SM("sm"), SN("sn"), SO("so"), SQ("sq"), SR("sr"), SS("ss"), ST("st"),
    SU("su"), SV("sv"), SW("sw"), TA("ta"), TE("te"), TG("tg"), TH("th"), TI("ti"),
    TK("tk"), TL("tl"), TN("tn"), TO("to"), TR("tr"), TS("ts"), TT("tt"), TW("tw"),
    TY("ty"), UG("ug"), UK("uk"), UR("ur"), UZ("uz"), VE("ve"), VI("vi"), VO("vo"),
    WA("wa"), WO("wo"), XH("xh"), YI("yi"), YO("yo"), ZA("za"), ZH("zh"), ZU("zu");

    public static final SupportedLanguage DEFAULT = EN;

    private static final Map<String, SupportedLanguage> BY_CODE = Arrays.stream(values())
            .collect(Collectors.toUnmodifiableMap(SupportedLanguage::getCode, Function.identity()));

    private final String code;

    SupportedLanguage(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }

    public static SupportedLanguage fromCode(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT;
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        int sepIdx = Math.max(normalized.indexOf('-'), normalized.indexOf('_'));
        if (sepIdx > 0) {
            normalized = normalized.substring(0, sepIdx);
        }
        return BY_CODE.getOrDefault(normalized, DEFAULT);
    }

    public static String resolveCode(String raw) {
        return fromCode(raw).getCode();
    }
}