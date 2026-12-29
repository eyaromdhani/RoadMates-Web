package tn.esprit.autoloc.trajets.controller;

import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class InstanceController {
    private final Environment env;
    public InstanceController(Environment env) { this.env = env; }

    @GetMapping("/instance")
    public String instance() {

        String hostname = env.getProperty("HOSTNAME", "local");
        String port = env.getProperty("local.server.port");

        return "Trajets - Instance: " + hostname
                + " - Port: " + port;
    }
}