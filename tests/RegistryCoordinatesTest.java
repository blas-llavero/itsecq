// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;
public final class RegistryCoordinatesTest {
    static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        for(String p:new String[]{"express","@types/node","lodash.merge","@babel/core"})check(RegistryCoordinates.npm(p));
        for(String p:new String[]{"../secret","https://example.com","@scope/../pkg","@scope/a/b","foo?bar","%2e%2e","Foo","foo..bar"})check(!RegistryCoordinates.npm(p));
        check(RegistryCoordinates.npmUrl("@types/node").equals("https://registry.npmjs.org/%40types%2Fnode/latest"));
        check(RegistryCoordinates.maven("org.apache.logging.log4j:log4j-core"));
        check(RegistryCoordinates.mavenUrl("org.apache.logging.log4j:log4j-core").equals("https://repo.maven.apache.org/maven2/org/apache/logging/log4j/log4j-core/maven-metadata.xml"));
        for(String p:new String[]{"a:../x","a..b:c","a:b:c","https://a:b","a:b?x","a:b/c","a:%2f","a:.x"})check(!RegistryCoordinates.maven(p));
        check(RegistryCoordinates.version("2.0.0-rc.1"));check(!RegistryCoordinates.version("https://x"));check(!RegistryCoordinates.version(""));check(!RegistryCoordinates.version(null));
        System.out.println("Registry coordinate tests passed");
    }
}
