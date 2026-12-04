// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;
public final class SbomCoordinatesTest {
    static void ok(String p,String v,String e,String n){
        SbomCoordinates.Mapping m=SbomCoordinates.parse(p,v);
        if(m==null||!e.equals(m.ecosystem)||!n.equals(m.pkg))throw new AssertionError(p);
    }
    static void bad(String p,String v){if(SbomCoordinates.parse(p,v)!=null)throw new AssertionError(p);}
    public static void main(String[] args){
        ok("pkg:pypi/requests@2.31.0","2.31.0","PyPI","requests");
        ok("pkg:npm/%40types/node@20.1.0","20.1.0","npm","@types/node");
        ok("pkg:maven/org.example/lib@1.2","1.2","Maven","org.example:lib");
        ok("pkg:golang/github.com/example/lib@v1.2.3","v1.2.3","Go","github.com/example/lib");
        ok("pkg:nuget/Example.Lib@1.0","1.0","NuGet","Example.Lib");
        ok("pkg:cargo/serde@1.0","1.0","crates.io","serde");
        ok("pkg:composer/vendor/package@1.0","1.0","Packagist","vendor/package");
        ok("pkg:gem/rake@13.0","13.0","RubyGems","rake");
        bad("pkg:pypi/requests@2.31.0","2.32.0");
        bad("pkg:pypi/requests@2.31.0?repository_url=x","2.31.0");
        bad("pkg:pypi/requests@2.31.0#src","2.31.0");
        bad("pkg:npm/%2e%2e/foo@1","1");bad("pkg:npm/foo%3Fbar@1","1");
        bad("pkg:maven/a/b/c@1","1");bad("pkg:generic/example@1","1");
        bad("pkg:npm/foo","1");bad("pkg:npm/foo@1","");
        System.out.println("SBOM coordinate tests passed");
    }
}
