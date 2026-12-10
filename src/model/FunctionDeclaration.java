package model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class FunctionDeclaration extends Expression {
    public String id;
    public List<String> params;
    public Map<String, String> paramTypes;
    public Map<String, String> locals;
    public List<Expression> expressions;
    public String returnType;

    public FunctionDeclaration(String id) {
        this.id = id;
        this.params = new ArrayList<>();
        this.paramTypes = new HashMap<>();
        this.locals = new HashMap<>();
        this.expressions = new ArrayList<>();
        this.returnType = null;
    }
}
