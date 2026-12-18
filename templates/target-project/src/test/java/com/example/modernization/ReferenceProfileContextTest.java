package com.example.modernization;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.modernization.reference.latefee.adapter.batch.LateFeeJob;
import com.example.modernization.reference.settlement.adapter.web.SettlementController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("reference")
class ReferenceProfileContextTest {

    @Autowired
    private ApplicationContext context;

    @Test
    void reference_profile_wires_both_slices() {
        assertThat(context.getBeansOfType(SettlementController.class)).hasSize(1);
        assertThat(context.getBeansOfType(LateFeeJob.class)).hasSize(1);
    }
}
