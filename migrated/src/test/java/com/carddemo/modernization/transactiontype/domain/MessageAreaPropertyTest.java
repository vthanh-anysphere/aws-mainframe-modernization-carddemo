package com.carddemo.modernization.transactiontype.domain;

import static org.assertj.core.api.Assertions.assertThat;

import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.StringLength;

/** STRING ... DELIMITED BY SIZE INTO WS-RETURN-MSG (BR-COBTUPDT-011). */
class MessageAreaPropertyTest {

    @Property
    @Label("BR-COBTUPDT-011: the area stays 80 characters and keeps what the new text does not cover")
    void string_overwrites_only_the_left_part(@ForAll @StringLength(max = 80) String first, @ForAll @StringLength(max = 120) String second) {
        MessageArea before = MessageArea.initial().string(first);
        MessageArea after = before.string(second);

        int written = Math.min(second.length(), MessageArea.LENGTH);
        assertThat(after.text()).hasSize(MessageArea.LENGTH);
        assertThat(after.text()).startsWith(second.substring(0, written));
        assertThat(after.text().substring(written)).isEqualTo(before.text().substring(written));
    }
}
