// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/** Restricted, unqualified PURL subset; ambiguous or private coordinates are not inferred. */
final class SbomCoordinates {
    static final class Mapping {
        final String ecosystem,pkg;
        Mapping(String ecosystem,String pkg){this.ecosystem=ecosystem;this.pkg=pkg;}
    }
    static Mapping parse(String purl,String version){
        if(purl==null||version==null||purl.length()>512||!purl.startsWith("pkg:")||
            purl.indexOf('?')>=0||purl.indexOf('#')>=0||!version.matches("[A-Za-z0-9][A-Za-z0-9._:+~-]{0,79}"))return null;
        int slash=purl.indexOf('/',4),at=purl.lastIndexOf('@');
        if(slash<5||at<=slash+1||at==purl.length()-1)return null;
        try{
            String type=purl.substring(4,slash),raw=purl.substring(slash+1,at);
            String name=URLDecoder.decode(raw.replace("+","%2B"),StandardCharsets.UTF_8.name());
            String ver=URLDecoder.decode(purl.substring(at+1).replace("+","%2B"),StandardCharsets.UTF_8.name());
            if(!version.equals(ver)||name.length()>150||name.contains("..")||!name.matches("[A-Za-z0-9@][A-Za-z0-9@._:/+~-]*"))return null;
            String eco;
            switch(type){
                case "pypi":eco="PyPI";if(!name.matches("[A-Za-z0-9](?:[A-Za-z0-9._-]*[A-Za-z0-9])?"))return null;break;
                case "npm":eco="npm";if(!RegistryCoordinates.npm(name))return null;break;
                case "maven":eco="Maven";if(name.indexOf('/')!=name.lastIndexOf('/')||name.indexOf('/')<1)return null;
                    name=name.replace('/',':');if(!RegistryCoordinates.maven(name))return null;break;
                case "golang":eco="Go";if(!name.matches("[A-Za-z0-9][A-Za-z0-9._~-]*(?:/[A-Za-z0-9][A-Za-z0-9._~-]*)+"))return null;break;
                case "nuget":eco="NuGet";if(!name.matches("[A-Za-z0-9][A-Za-z0-9._-]*"))return null;break;
                case "cargo":eco="crates.io";if(!name.matches("[A-Za-z0-9][A-Za-z0-9_-]*"))return null;break;
                case "composer":eco="Packagist";if(!name.matches("[A-Za-z0-9][A-Za-z0-9._-]*/[A-Za-z0-9][A-Za-z0-9._-]*"))return null;break;
                case "gem":eco="RubyGems";if(!name.matches("[A-Za-z0-9][A-Za-z0-9._-]*"))return null;break;
                default:return null;
            }
            return new Mapping(eco,name);
        }catch(Exception e){return null;}
    }
}
