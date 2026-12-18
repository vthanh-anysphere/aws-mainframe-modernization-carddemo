package com.carddemo.modernization;

import static org.assertj.core.api.Assertions.assertThat;

import com.carddemo.modernization.reference.latefee.adapter.batch.LateFeeJob;
import com.carddemo.modernization.reference.settlement.adapter.web.SettlementController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

/** The reference slices are examples for agents, not features: a production context never contains them. */
@SpringBootTest
class ApplicationContextTest {

    @Autowired
    private ApplicationContext context;

    @Test
    void reference_slices_are_off_without_their_profile() {
        assertThat(context.getBeansOfType(SettlementController.class)).isEmpty();
        assertThat(context.getBeansOfType(LateFeeJob.class)).isEmpty();
    }
}
