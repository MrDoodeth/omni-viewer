package com.cgvsu.render_engine;

import java.util.ArrayList;
import java.util.List;

public class Lights {
    List<Light> lights;
    public Lights(){
        lights = new ArrayList<>();
    }
    public void addLight(Light e){
        lights.add(e);
    }
    public void removeLight(Light e){
        lights.remove(e);
    }
}
