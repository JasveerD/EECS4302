package model;

import java.util.ArrayList;
import java.util.List;

import model.logical.LogicalOperation;

public class For extends Expression {
    public Assignment initialization;
    public LogicalOperation condition;
    public Assignment iteration;
    public List<Expression> expressions;

    public For() {
        this.initialization = null;
        this.condition = null;
        this.iteration = null;
        this.expressions = new ArrayList<>();
    }
}
