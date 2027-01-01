package com.spotopen.s23;

interface ISpotShellService {
    void destroy() = 16777114;
    boolean grantWriteSecureSettings(String packageName) = 1;
}
