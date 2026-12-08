package com.mycompany.myshop.backend.contract.external;

import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

public final class ExternalSystemSimulator {

    private static final int PORT = 9000;

    private static final DockerImageName IMAGE =
        DockerImageName.parse("myshop/external-system-simulators:contract-test");

    // Resolved on first use, not in a static initializer: a failure to start the simulator then
    // surfaces as the IllegalStateException below, naming EXTERNAL_SIMULATOR_BASE_URL, instead of
    // an ExceptionInInitializerError followed by an opaque NoClassDefFoundError in every later test.
    private static String rootUrl;

    private ExternalSystemSimulator() {
    }

    public static synchronized String baseUrl(String systemPath) {
        if (rootUrl == null) {
            rootUrl = resolveRootUrl();
        }
        return rootUrl + systemPath;
    }

    private static String resolveRootUrl() {
        var override = System.getenv("EXTERNAL_SIMULATOR_BASE_URL");
        if (override != null && !override.isBlank()) {
            return override.replaceAll("/+$", "");
        }
        return start();
    }

    private static String start() {
        var simulator = new GenericContainer<>(IMAGE)
            .withExposedPorts(PORT)
            .waitingFor(Wait.forHttp("/erp/health").forPort(PORT).forStatusCode(200));

        try {
            simulator.start();
        } catch (RuntimeException e) {
            throw new IllegalStateException("Could not start the external-system simulator from image "
                + IMAGE + ". Build it first with `./gradlew externalSimulatorImage` — the "
                + "`external-contract-real` suite in component-tests.yaml runs that task for you. To "
                + "run against an already-running simulator instead, set EXTERNAL_SIMULATOR_BASE_URL "
                + "to its root URL.", e);
        }

        return "http://" + simulator.getHost() + ":" + simulator.getMappedPort(PORT);
    }
}
