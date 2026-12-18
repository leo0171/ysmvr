package com.elfmcys.ysmvr;

import org.joml.Vector3f;
import org.joml.Quaternionf;

/** Stateless bridge to the production joint solvers. No client, tracker, config or global pose state. */
public final class LabIkAdapter {
    public record Chain(Vector3f joint,Vector3f end) {}
    private static Quaternionf rotation(Vector3f e) {
        return new Quaternionf().rotationZYX(e.z,e.y,e.x);
    }
    public static Chain solve(boolean arm,boolean horizontal,Vector3f root,float segment,
                              Vector3f target,Vector3f hint,boolean left) {
        var mid=new Vector3f(root).add(0,-segment,0);
        var end=new Vector3f(mid).add(0,-segment,0);
        var parent=new Quaternionf();
        var upper=new Quaternionf();
        var lower=new Quaternionf();
        var angles=arm?LyingLimbIk.solveArm(root,mid,end,target,hint,parent,upper,lower):
                horizontal?LyingLimbIk.solveLeg(root,mid,end,target,hint,parent,upper,lower):
                        LyingLimbIk.fitStandingLeg(root,mid,end,target,
                                hint==null?null:new Vector3f(hint).sub(target),!left,parent,upper,lower);
        if(angles==null)return null;
        var a=rotation(angles.upper());
        var middle=a.transform(new Vector3f(0,-segment,0)).add(root);
        var tip=a.mul(rotation(angles.lower())).transform(new Vector3f(0,-segment,0)).add(middle);
        return middle.isFinite()&&tip.isFinite()?new Chain(middle,tip):null;
    }
}
