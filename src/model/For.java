package model;

import java.util.ArrayList;
import java.util.List;

import model.arithmetic.ArithmeticOperation;

public class For extends Expression {
    public ArithmeticOperation start;
    public ArithmeticOperation end;
    public ArithmeticOperation step;
    public List<Expression> expressions;

    public For(ArithmeticOperation start, ArithmeticOperation end, ArithmeticOperation step) {
        this.start = start;
        this.end = end;
        this.step = step;
        this.expressions = new ArrayList<>();
    }
}
