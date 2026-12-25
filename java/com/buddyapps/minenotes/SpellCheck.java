package com.buddyapps.minenotes;

import java.util.*;
import java.util.regex.*;

public final class SpellCheck {
    private SpellCheck() {}

    // URL, e-posta, sürüm ve dosya adlarını noktalama kurallarından koru
    private static final Pattern PROTECTED_TOKENS = Pattern.compile(
        "(https?://[^\\s]+|www\\.[^\\s]+|[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}|\\bv?\\d+\\.\\d+(?:\\.\\d+)*\\b|\\b[A-Za-z0-9_-]+\\.[a-zA-Z]{1,5}\\b)"
    );

    private static String maskProtected(String text, List<String> tokens) {
        if (text == null || text.isEmpty()) return "";
        Matcher m = PROTECTED_TOKENS.matcher(text);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            int idx = tokens.size();
            tokens.add(m.group(1));
            m.appendReplacement(sb, Matcher.quoteReplacement("\u0000P" + idx + "\u0000"));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static String unmaskProtected(String text, List<String> tokens) {
        String s = text;
        for (int i = 0; i < tokens.size(); i++) {
            s = s.replace("\u0000P" + i + "\u0000", tokens.get(i));
        }
        return s;
    }

    public static boolean hasIssue(String text) {
        if (text == null || text.trim().isEmpty()) return false;
        return !summarize(text).startsWith(I18n.t("Yazım denetimi: sorun bulunamadı"));
    }

    public static String summarize(String text) {
        List<String> issues = new ArrayList<String>();
        if (text == null || text.trim().isEmpty()) return I18n.t("Yazım denetimi: metin boş.");
        String masked = maskProtected(text, new ArrayList<String>());

        if (Pattern.compile(I18n.t(" {3,}")).matcher(masked).find()) issues.add(I18n.t("Üç veya daha fazla ardışık boşluk var."));
        if (Pattern.compile(I18n.t("[ \t]+(\\r?\\n)")).matcher(masked).find()) issues.add(I18n.t("Satır sonunda gereksiz boşluk var."));
        if (Pattern.compile(I18n.t("[ \t]+([,.!?;:])")).matcher(masked).find()) issues.add(I18n.t("Noktalama işaretinden önce boşluk var."));
        if (Pattern.compile(I18n.t("[.!?][A-Za-zÇĞİÖŞÜçğıöşü]")).matcher(masked).find()) issues.add(I18n.t("Cümle sonundan sonraki kelimede boşluk eksik."));
        if (Pattern.compile(I18n.t("\\b(birşey|birşeyler|hiçbirşey|herşey)\\b"), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(masked).find()) {
            issues.add(I18n.t("'bir şey' / 'hiçbir şey' / 'her şey' ayrı yazılmalı."));
        }
        if (Pattern.compile(I18n.t("\\b(tesekkurler|tşk)\\b"), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(masked).find()) {
            issues.add(I18n.t("'teşekkürler' veya 'teşekkür ederim' yazımını kullanın."));
        }
        if (Pattern.compile("\\b(Turkiye|Istanbul)\\b").matcher(masked).find()) {
            issues.add(I18n.t("Türkçe karakter kullanımını kontrol edin (Türkiye, İstanbul)."));
        }
        if (Pattern.compile(I18n.t("\\b([\\p{L}\\p{N}_]+)[ \\t]+\\1\\b"), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(masked).find()) {
            issues.add(I18n.t("Tekrar eden kelime var."));
        }
        if (Pattern.compile(",[^\\s0-9\\u0000]").matcher(masked).find()) {
            issues.add(I18n.t("Virgül sonrası boşluk ekleyin."));
        }

        if (issues.isEmpty()) return I18n.t("Yazım denetimi: sorun bulunamadı (çevrimdışı temel kontrol).");
        StringBuilder sb = new StringBuilder(I18n.t("Yazım önerileri:\n"));
        int n = Math.min(5, issues.size());
        for (int i = 0; i < n; i++) sb.append(I18n.t("• ")).append(issues.get(i)).append("\n");
        if (issues.size() > n) sb.append(I18n.t("• ...ve ")).append(issues.size() - n).append(I18n.t(" öneri daha."));
        return sb.toString().trim();
    }

    public static String applySafeFixes(String text) {
        if (text == null || text.isEmpty()) return "";
        List<String> tokens = new ArrayList<String>();
        String s = maskProtected(text, tokens);
        // Satır sonlarını koru: yalnızca satır içi yatay boşlukları düzenle
        s = s.replaceAll(I18n.t("[ \\t]+(\\r?\\n)"), "$1");
        s = s.replaceAll(I18n.t(" {3,}"), I18n.t(" "));
        s = s.replaceAll(I18n.t("[ \\t]+([,.!?;:])"), "$1");
        s = s.replaceAll(I18n.t("([.!?])([A-Za-zÇĞİÖŞÜçğıöşü])"), I18n.t("$1 $2"));
        s = s.replaceAll(I18n.t("(?iu)\\b([\\p{L}\\p{N}_]+)[ \\t]+\\1\\b"), "$1");
        s = s.replaceAll("(?<![0-9]),([^\\s0-9\\u0000])", I18n.t(", $1"));
        return unmaskProtected(s, tokens);
    }
}
