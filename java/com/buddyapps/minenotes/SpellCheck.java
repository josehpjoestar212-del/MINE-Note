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
        return !summarize(text).startsWith("Yazım denetimi: sorun bulunamadı");
    }

    public static String summarize(String text) {
        List<String> issues = new ArrayList<String>();
        if (text == null || text.trim().isEmpty()) return "Yazım denetimi: metin boş.";
        String masked = maskProtected(text, new ArrayList<String>());

        if (Pattern.compile(" {3,}").matcher(masked).find()) issues.add("Üç veya daha fazla ardışık boşluk var.");
        if (Pattern.compile("[ \t]+(\\r?\\n)").matcher(masked).find()) issues.add("Satır sonunda gereksiz boşluk var.");
        if (Pattern.compile("[ \t]+([,.!?;:])").matcher(masked).find()) issues.add("Noktalama işaretinden önce boşluk var.");
        if (Pattern.compile("[.!?][A-Za-zÇĞİÖŞÜçğıöşü]").matcher(masked).find()) issues.add("Cümle sonundan sonraki kelimede boşluk eksik.");
        if (Pattern.compile("\\b(birşey|birşeyler|hiçbirşey|herşey)\\b", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(masked).find()) {
            issues.add("'bir şey' / 'hiçbir şey' / 'her şey' ayrı yazılmalı.");
        }
        if (Pattern.compile("\\b(tesekkurler|tşk)\\b", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(masked).find()) {
            issues.add("'teşekkürler' veya 'teşekkür ederim' yazımını kullanın.");
        }
        if (Pattern.compile("\\b(Turkiye|Istanbul)\\b").matcher(masked).find()) {
            issues.add("Türkçe karakter kullanımını kontrol edin (Türkiye, İstanbul).");
        }
        if (Pattern.compile("\\b([\\p{L}\\p{N}_]+)[ \\t]+\\1\\b", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(masked).find()) {
            issues.add("Tekrar eden kelime var.");
        }
        if (Pattern.compile(",[^\\s0-9\\u0000]").matcher(masked).find()) {
            issues.add("Virgül sonrası boşluk ekleyin.");
        }

        if (issues.isEmpty()) return "Yazım denetimi: sorun bulunamadı (çevrimdışı temel kontrol).";
        StringBuilder sb = new StringBuilder("Yazım önerileri:\n");
        int n = Math.min(5, issues.size());
        for (int i = 0; i < n; i++) sb.append("• ").append(issues.get(i)).append("\n");
        if (issues.size() > n) sb.append("• ...ve ").append(issues.size() - n).append(" öneri daha.");
        return sb.toString().trim();
    }

    public static String applySafeFixes(String text) {
        if (text == null || text.isEmpty()) return "";
        List<String> tokens = new ArrayList<String>();
        String s = maskProtected(text, tokens);
        // Satır sonlarını koru: yalnızca satır içi yatay boşlukları düzenle
        s = s.replaceAll("[ \\t]+(\\r?\\n)", "$1");
        s = s.replaceAll(" {3,}", " ");
        s = s.replaceAll("[ \\t]+([,.!?;:])", "$1");
        s = s.replaceAll("([.!?])([A-Za-zÇĞİÖŞÜçğıöşü])", "$1 $2");
        s = s.replaceAll("(?iu)\\b([\\p{L}\\p{N}_]+)[ \\t]+\\1\\b", "$1");
        s = s.replaceAll("(?<![0-9]),([^\\s0-9\\u0000])", ", $1");
        return unmaskProtected(s, tokens);
    }
}
