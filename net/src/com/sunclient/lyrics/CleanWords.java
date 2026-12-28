package com.sunclient.lyrics;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * "Hide swear words": swear words keep their first letter (f***), slurs lose all of them. A word keeps its length, so its
 * syllables keep their times. Only whole words count: Scunthorpe, cocktail and snigger stay as they are.
 */
final class CleanWords {
    private static final Pattern SLUR = Pattern.compile(
            "n+[i1]+g+g+(?!ard)[a-z]*|(sand|wig)n[i1]gg[a-z]*|f+a+g+(s|g?[eio]ts?|gy)?|ret+ard(s|ed)?|tran+(y|ies)|k[i1]kes?|sp[i1]cs?|ch[i1]nks?|coons?|pak[i1]s?|dykes?|gooks?|wetbacks?");
    private static final Pattern SWEAR = Pattern.compile(
            "[a-z]*f+u+c+k+[a-z]*|(mutha|mother)f[a-z]*|(bull|horse|dip|ape|bat|chicken)?s+h+[i1]+t+(s|ty|tier|tiest|ted|ting|tin|ter|head|heads|show|hole|holes|face)?"
            + "|[a-z]*b+[i1]+t+c+h+[a-z]*|c+u+n+t+(s|y)?|d+[i1]+c+k+(s|head|heads)?|c+o+c+k+(s|sucker|suckers|sucking)?|p+u+s+s+(y|ys|ies)|(ass|arse)holes?|wh+ores?|sluts?|slutty|wankers?|twats?");

    private CleanWords() {}

    static String clean(String word) {
        StringBuilder letters = new StringBuilder();
        for (char c : word.toLowerCase(Locale.ROOT).toCharArray()) {
            if (c == '$') c = 's';
            if (c == '@') c = 'a';
            if (c >= 'a' && c <= 'z' || c == '1') letters.append(c);
        }
        String w = letters.toString();
        boolean slur = SLUR.matcher(w).matches();
        if (!slur && !SWEAR.matcher(w).matches()) {
            // "bitch-ass", "ooh/shit": each part for itself
            int cut = -1;
            for (int i = 1; i < word.length() - 1 && cut < 0; i++) if ("-/\u2010\u2013\u2014".indexOf(word.charAt(i)) >= 0) cut = i;
            return cut < 0 ? word : clean(word.substring(0, cut)) + word.charAt(cut) + clean(word.substring(cut + 1));
        }
        StringBuilder out = new StringBuilder(word);
        boolean first = !slur;
        for (int i = 0; i < out.length(); i++) {
            char c = out.charAt(i);
            if (!Character.isLetterOrDigit(c) && c != '$' && c != '@') continue;
            if (first) first = false; else out.setCharAt(i, '*');
        }
        return out.toString();
    }
}
