// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.util.function.IntPredicate;

/** Stages a single guidance row; no partial row survives rejection or failure. */
final class GuidanceRows {
    private GuidanceRows(){}
    static boolean append(String[] answers,String[] models,String[] dates,int next,int index,
                          String answer,String model,String date,IntPredicate fits){
        if(index!=next||index<0||index>=answers.length||models.length!=answers.length||dates.length!=answers.length
            ||answers[index]!=null||models[index]!=null||dates[index]!=null
            ||answer==null||model==null||date==null||fits==null)return false;
        answers[index]=answer;models[index]=model;dates[index]=date;
        boolean accepted=false;
        try{
            accepted=fits.test(index+1);
            return accepted;
        }finally{
            if(!accepted){answers[index]=null;models[index]=null;dates[index]=null;}
        }
    }
}
