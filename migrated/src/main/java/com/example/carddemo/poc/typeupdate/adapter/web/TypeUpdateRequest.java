package com.example.carddemo.poc.typeupdate.adapter.web;

import com.example.carddemo.poc.typeupdate.application.ScreenRequest;
import com.example.carddemo.poc.typeupdate.domain.AidKey;
import com.example.carddemo.poc.typeupdate.domain.Alphanumeric;
import com.example.carddemo.poc.typeupdate.domain.TypeDetails;
import java.util.Base64;

/**
 * One terminal interaction with CTTU: the COMMAREA returned by the previous task (Base64, absent on first start),
 * the attention key by its DFHAID name, and the two input fields. An absent field is one BMS did not receive
 * (LOW-VALUES); a present one is padded with spaces to its BMS length (assumption, MIGRATION_NOTES.md).
 */
public record TypeUpdateRequest(String commarea, String aid, String trtypcd, String trtydsc) {

    public ScreenRequest toScreenRequest() {
        byte[] area = commarea == null ? new byte[0] : Base64.getDecoder().decode(commarea);
        return new ScreenRequest(CommareaCodec.decode(area), aidKey(aid),
                field(trtypcd, TypeDetails.TYPE_LENGTH), field(trtydsc, TypeDetails.DESCRIPTION_LENGTH));
    }

    static AidKey aidKey(String name) {
        for (AidKey key : AidKey.values()) {
            if (key.name().equals(name)) {
                return key;
            }
        }
        return AidKey.OTHER;
    }

    private static String field(String value, int length) {
        return value == null ? Alphanumeric.lowValues(length) : Alphanumeric.move(value, length);
    }
}
