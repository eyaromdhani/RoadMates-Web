package tn.esprit.autoloc.avis.exception;

public class RemoteServiceUnavailableException extends RuntimeException {

    private final String serviceName;
    private final String operation;

    public RemoteServiceUnavailableException(String serviceName, String operation, Throwable cause) {
        super("Le microservice " + serviceName + " est temporairement indisponible", cause);
        this.serviceName = serviceName;
        this.operation = operation;
    }

    public String getServiceName() {
        return serviceName;
    }

    public String getOperation() {
        return operation;
    }
}
