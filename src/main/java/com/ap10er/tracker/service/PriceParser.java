package com.ap10er.tracker.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Парсинг цен Wildberries вида "302,50 BYN", "1 234,56 BYN", "1 234 BYN", "590". */
final class PriceParser {

    private static final Pattern PRICE = Pattern.compile(
            "(\\d{1,3}(?:[\\s\\u00A0\\u202F]\\d{3})+(?:[.,]\\d{1,2})?|\\d+(?:[.,]\\d{1,2})?)"
    );

    private PriceParser() {
    }

    static BigDecimal parse(String raw) {
        if (raw == null) {
            return null;
        }
        String normalized = raw.replace('\u00A0', ' ').replace('\u202F', ' ').trim();
        Matcher matcher = PRICE.matcher(normalized);
        if (!matcher.find()) {
            return null;
        }
        String found = matcher.group(1).replace(" ", "");
        int sep = Math.max(found.lastIndexOf('.'), found.lastIndexOf(','));
        String decimal;
        if (sep < 0) {
            decimal = found + ".00";
        } else {
            decimal = found.substring(0, sep) + "." + found.substring(sep + 1);
        }
        try {
            return new BigDecimal(decimal).setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
