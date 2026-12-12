package ua.edu.sumdu.personnel.ui;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;

public final class Format {
    private Format() { }
    public static String money(BigDecimal value) {
        NumberFormat format = NumberFormat.getNumberInstance(Locale.forLanguageTag("uk-UA"));
        format.setMinimumFractionDigits(2); format.setMaximumFractionDigits(2);
        return format.format(value);
    }
}
