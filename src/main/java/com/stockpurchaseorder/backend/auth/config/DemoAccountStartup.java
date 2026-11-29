package com.stockpurchaseorder.backend.auth.config;

import com.stockpurchaseorder.backend.auth.service.DemoAccountProvisioner;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name="stockflow.demo.enabled", havingValue="true")
public class DemoAccountStartup implements ApplicationRunner {
    private final DemoAccountProvisioner provisioner;
    public DemoAccountStartup(DemoAccountProvisioner provisioner){this.provisioner=provisioner;}
    @Override public void run(ApplicationArguments args){provisioner.restore();}
}
