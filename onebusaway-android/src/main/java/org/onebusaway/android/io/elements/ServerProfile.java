package org.onebusaway.android.io.elements;

/**
 * Represents a named server profile containing OBA and OTP API URLs.
 * Used to save and switch between different server configurations.
 */
public class ServerProfile {
    private String name;
    private String obaUrl;
    private String otpUrl;

    public ServerProfile() {
    }

    public ServerProfile(String name, String obaUrl, String otpUrl) {
        this.name = name;
        this.obaUrl = obaUrl;
        this.otpUrl = otpUrl;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getObaUrl() {
        return obaUrl;
    }

    public void setObaUrl(String obaUrl) {
        this.obaUrl = obaUrl;
    }

    public String getOtpUrl() {
        return otpUrl;
    }

    public void setOtpUrl(String otpUrl) {
        this.otpUrl = otpUrl;
    }
}
