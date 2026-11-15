package model;

import java.util.ArrayList;
import java.util.List;

public class Conditional extends Expression {
    public List<IfBlock> ifBlocks;

    public Conditional() {
        this.ifBlocks = new ArrayList<>();
    }
}
