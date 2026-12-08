package com.stockpurchaseorder.backend.auth.config;

import com.stockpurchaseorder.backend.auth.service.DemoAccountProvisioner;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "stockflow.demo.enabled", havingValue = "true")
public class DemoAccountStartup implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DemoAccountStartup.class);
    private final DemoAccountProvisioner provisioner;
    private final MeterRegistry meters;

    public DemoAccountStartup(DemoAccountProvisioner provisioner, MeterRegistry meters) {
        this.provisioner = provisioner;
        this.meters = meters;
    }

    @Override
    public void run(ApplicationArguments args) {
        Timer.Sample sample = Timer.start(meters);
        String outcome = "failure";
        try {
            provisioner.restore();
            outcome = "success";
        } finally {
            long elapsedNanos = sample.stop(meters.timer("stockflow.demo.provisioning", "outcome", outcome));
            log.info("Demo account provisioning completed: outcome={}, durationMs={}",
                    outcome, elapsedNanos / 1_000_000);
        }
    }
}
