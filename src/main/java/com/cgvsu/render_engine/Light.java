package com.cgvsu.render_engine;

import com.cgvsu.math.Vector3f;
import javafx.scene.paint.Color;

import java.util.List;

public class Light{
    private Vector3f pos;
    private Color color;
    public Light(Color color, Vector3f pos){
        this.color = color;
        this.pos = pos;
    }
    public Color getColor() {
        return color;
    }
    public Vector3f getPos(){
        return pos;
    }
}
