package com.example.modernization.poc.cotrtlic;

import com.example.modernization.shared.BusinessRule;
import org.springframework.stereotype.Component;

/**
 * Stand-in for the Db2 message formatter DSNTIAC called from 9999-FORMAT-DB2-MESSAGE
 * (CSDB2RPY.cpy:57-62). COTRTLIC always calls it with a message-area length of 0, because
 * INITIALIZE WS-MISC-STORAGE (COTRTLIC.cbl:500) wipes the VALUE +720 of WS-DSNTIAC-MESG-LEN.
 * DSNTIAR/DSNTIAC reject a message area shorter than the minimum with return code 12 and leave
 * the area untouched, so the default result is RC 12 and no text. Replace this bean once a
 * legacy capture shows the exact detail text.
 */
@Component
public class CotrtlicDsntiac {

    public static final int RC_MESSAGE_AREA_TOO_SMALL = 12;
    static final int MINIMUM_MESSAGE_AREA = 240;

    /** @param formattedText text written into WS-DSNTIAC-FMTD-TEXT, or null when the area is untouched */
    public record Result(int returnCode, String formattedText) {}

    @BusinessRule("BR-COTRTLIC-036")
    public Result format(int sqlcode, int messageAreaLength) {
        if (messageAreaLength < MINIMUM_MESSAGE_AREA) {
            return new Result(RC_MESSAGE_AREA_TOO_SMALL, null);
        }
        return new Result(0, null);
    }
}
