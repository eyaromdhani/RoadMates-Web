const { Eureka } = require('eureka-js-client');

module.exports = function createEurekaClient(port) {
    const host = process.env.EUREKA_HOSTNAME || 'localhost';
    const ipAddr = process.env.EUREKA_IP_ADDR || '127.0.0.1';
    const serviceUrls = process.env.EUREKA_URLS
        ? process.env.EUREKA_URLS.split(',').map(u => u.trim()).filter(Boolean)
        : [
            'http://peer1:8761/eureka/apps/',
            'http://peer2:8762/eureka/apps/',
        ];
    const p = Number(port);

    return new Eureka({
        instance: {
            app: 'NOTIFICATION',
            instanceId: `notification:${p}`,          // unique par instance
            hostName: host,
            ipAddr,
            port: { $: p, '@enabled': true },
            vipAddress: 'notification',
            statusPageUrl: `http://${host}:${p}/info`,
            healthCheckUrl: `http://${host}:${p}/health`,
            dataCenterInfo: {
                '@class': 'com.netflix.appinfo.InstanceInfo$DefaultDataCenterInfo',
                name: 'MyOwn',
            },
        },
        eureka: {
            serviceUrls: {
                default: serviceUrls,
            },
            registerWithEureka: true,
            fetchRegistry: true,
        },
    });
};