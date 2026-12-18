package com.carddemo.modernization.reference.latefee.adapter.batch;

import com.carddemo.modernization.platform.cobol.Money;
import com.carddemo.modernization.reference.latefee.application.AssessLateFees;
import com.carddemo.modernization.reference.latefee.domain.LateFeeCalculator;
import com.carddemo.modernization.reference.latefee.domain.LateFeePolicy;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/** Framework wiring stays in the adapter, so the domain and application layers have no Spring dependency. */
@Profile(LateFeeConfiguration.PROFILE)
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(LateFeeProperties.class)
public class LateFeeConfiguration {

    /** Reference slices start only with this profile; a production deployment never enables it. */
    public static final String PROFILE = "reference";

    @Bean
    LateFeePolicy lateFeePolicy(LateFeeProperties p) {
        return new LateFeePolicy(p.monthlyRate(),
                Money.of(p.minimumFee().toPlainString(), LateFeeCalculator.FEE),
                Money.of(p.maximumFee().toPlainString(), LateFeeCalculator.FEE),
                p.graceDays());
    }

    @Bean
    AssessLateFees assessLateFees(LateFeePolicy policy) {
        return new AssessLateFees(new LateFeeCalculator(policy));
    }

    @Bean
    LateFeeJob lateFeeJob(AssessLateFees useCase) {
        return new LateFeeJob(useCase);
    }
}
