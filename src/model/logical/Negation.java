package model.logical;

public class Negation extends LogicalOperation {

    public LogicalOperation value;

    public Negation(LogicalOperation value) {
        this.value = value;
    }
}
