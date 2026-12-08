package com.stockpurchaseorder.backend.auth.config;

import com.stockpurchaseorder.backend.auth.service.DemoAccountProvisioner;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DemoAccountStartupTest {
    @Test
    void recordsSuccessfulProvisioning() {
        var provisioner = mock(DemoAccountProvisioner.class);
        var meters = new SimpleMeterRegistry();
        try {
            new DemoAccountStartup(provisioner, meters).run(new DefaultApplicationArguments());
            verify(provisioner).restore();
            assertEquals(1L, meters.get("stockflow.demo.provisioning")
                    .tag("outcome", "success").timer().count());
        } finally {
            meters.close();
        }
    }

    @Test
    void recordsFailureAndPreservesStartupFailure() {
        var provisioner = mock(DemoAccountProvisioner.class);
        var failure = new IllegalStateException("Provisioning failed");
        doThrow(failure).when(provisioner).restore();
        var meters = new SimpleMeterRegistry();
        try {
            var startup = new DemoAccountStartup(provisioner, meters);
            assertSame(failure, assertThrows(IllegalStateException.class,
                    () -> startup.run(new DefaultApplicationArguments())));
            assertEquals(1L, meters.get("stockflow.demo.provisioning")
                    .tag("outcome", "failure").timer().count());
        } finally {
            meters.close();
        }
    }
}
