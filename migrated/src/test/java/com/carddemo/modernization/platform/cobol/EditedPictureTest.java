package com.carddemo.modernization.platform.cobol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

class EditedPictureTest {

    @ParameterizedTest(name = "{0} <- {1} = [{2}]")
    @CsvSource(delimiter = '|', quoteCharacter = '"', value = {
        "ZZZ,ZZ9.99   | 1234.5    | \"  1,234.50\"",
        "ZZZ,ZZ9.99   | 0         | \"      0.00\"",
        "ZZZ,ZZ9.99   | 1234567.891 | \"234,567.89\"",
        "ZZZ.ZZ       | 0         | \"      \"",
        "ZZZ.ZZ       | 0.05      | \"   .05\"",
        "***,**9.99   | 12.5      | \"*****12.50\"",
        "***.**       | 0         | \"***.**\"",
        "$$$,$$9.99   | 1234.5    | \" $1,234.50\"",
        "$$$,$$9.99   | 5         | \"     $5.00\"",
        "$$$9.99      | 0         | \"  $0.00\"",
        "-ZZZ9.99     | -12.3     | \"-  12.30\"",
        "-ZZZ9.99     | 12.3      | \"   12.30\"",
        "ZZZ9.99-     | -12.3     | \"  12.30-\"",
        "ZZZ9.99CR    | -1        | \"   1.00CR\"",
        "ZZZ9.99DB    | 1         | \"   1.00  \"",
        "----9.99     | -12.3     | \"  -12.30\"",
        "+++9         | 5         | \"  +5\"",
        "+++9         | -5        | \"  -5\"",
        "99/99/99     | 123199    | \"12/31/99\"",
        "999B999      | 123456    | \"123 456\"",
        "9990         | 123       | \"1230\"",
        "Z,ZZ9        | 5         | \"    5\"",
        "ZZ9          | -5        | \"  5\"",
        "ZZ9.99       | 1.999     | \"  1.99\"",
        "Z(4)9.9(2)   | 42.1      | \"   42.10\"",
    })
    void formatsLikeAMoveToANumericEditedField(String picture, String value, String expected) {
        EditedPicture pic = EditedPicture.of(picture.strip());
        assertThat(pic.format(new BigDecimal(value.strip()))).isEqualTo(expected).hasSize(pic.length());
    }

    @Test
    void unsupportedSymbolsAreRejectedNotGuessed() {
        assertThatThrownBy(() -> EditedPicture.of("ZZ9V99")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EditedPicture.of("ZZ**9")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EditedPicture.of("ZZ-9")).isInstanceOf(IllegalArgumentException.class);
    }
}
