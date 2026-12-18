package tn.esprit.autoloc.avis.config;

import tn.esprit.autoloc.avis.exception.RemoteServiceUnavailableException;

public class InterServiceCallTimeoutException extends RemoteServiceUnavailableException {

    public InterServiceCallTimeoutException(String serviceName, String operation, Throwable cause) {
        super(serviceName, operation, cause);
    }
}
