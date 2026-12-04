// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

/** Strict public registry coordinate subset. Never accepts arbitrary URLs. */
final class RegistryCoordinates {
    static boolean npm(String name){
        return name!=null&&name.length()<=150&&name.matches("(?:@[a-z0-9][a-z0-9_-]*(?:\\.[a-z0-9_-]+)*/)?[a-z0-9][a-z0-9_-]*(?:\\.[a-z0-9_-]+)*");
    }
    static boolean maven(String name){
        return name!=null&&name.length()<=150&&name.matches("[A-Za-z0-9_][A-Za-z0-9_-]*(?:\\.[A-Za-z0-9_][A-Za-z0-9_-]*)*:[A-Za-z0-9_][A-Za-z0-9_-]*(?:\\.[A-Za-z0-9_][A-Za-z0-9_-]*)*");
    }
    static String npmUrl(String name){
        if(!npm(name))throw new IllegalArgumentException("Invalid package");
        return "https://registry.npmjs.org/"+name.replace("@","%40").replace("/","%2F")+"/latest";
    }
    static String mavenUrl(String name){
        if(!maven(name))throw new IllegalArgumentException("Invalid coordinate");
        String[] parts=name.split(":",-1);
        return "https://repo.maven.apache.org/maven2/"+parts[0].replace('.','/')+"/"+parts[1]+"/maven-metadata.xml";
    }
    static boolean version(String v){
        return v!=null&&v.matches("[A-Za-z0-9][A-Za-z0-9._+!~-]{0,79}");
    }
}
