package model;

import antlr.ExprBaseVisitor;
import antlr.ExprParser.*;
import model.arithmetic.*;
import model.logical.*;

import java.util.*;

import org.antlr.v4.runtime.tree.ParseTree;
import org.antlr.v4.runtime.tree.TerminalNode;

public class AntlrToExpression extends ExprBaseVisitor<Expression> {
    public List<String> vars;
    public Map<String, String> varTypes;    // Map var name to type
    private List<String> semanticErrors;
    private Map<String, Map<String, String>> modDecls;  // stores declared modules and their variables/functions
    private Map<String, FunctionDeclaration> funcs; // stores functions so the parameters can be pulled into scope to verify the signature is correct when calling the function after declaration
    private Map<String, String> parents;

    // these are used to keep track of scope
    private String currModule;
    public List<String> params;
    public Map<String, String> paramTypes;

    public AntlrToExpression(List<String> semanticErrors) {
        this.vars = new ArrayList<>();
        this.varTypes = new HashMap<>();
        this.semanticErrors = semanticErrors;
        this.modDecls = new HashMap<>();
        this.funcs = new HashMap<>();
        this.parents = new HashMap<>();
        this.currModule = null;
        this.params = null;
        this.paramTypes = null;
    }

    private String validateType(String id, TypeContext typeToken) {
        String type = null;
        if (typeToken.ID() != null) { // returning module type, instead of int/bool
            if (!modDecls.containsKey(typeToken.ID().getText())) { // if module type hasn't been declared
                int line = typeToken.ID().getSymbol().getLine();
                int column = typeToken.ID().getSymbol().getCharPositionInLine() + 1;
                semanticErrors.add("Error at " + line + "," + column + ": Invalid return type for function `" + id + "`");
            } else {
                type = typeToken.ID().getText(); // set return type to module type
            }
        } else {
            type = typeToken.getText();  // otherwise set return type to int/bool
        }
        return type;
    }

    private String resolveType(String path) {
        // split dotted variable name
        String[] parts = path.split("\\.");
        String type;
        if (params != null && paramTypes.containsKey(parts[0])) {
            type = paramTypes.get(parts[0]);
        } else {
            type = varTypes.get(parts[0]);
        }

        for (int i = 1; i < parts.length && type != null; i++) {
            String found = null;
            Set<String> seen = new HashSet<>();
            // look for the field in this module, then in each parent module
            for (String m = type; m != null && found == null && seen.add(m); m = parents.get(m)) {
                Map<String, String> decls = modDecls.get(m);
                if (decls != null) {
                    found = decls.get(parts[i]);
                }
            }
            type = found;
        }
        return type;
    }

    private boolean isSubtype(String subtype, String supertype) {
        while (subtype != null) {
            if (supertype.equals(subtype)) {
                return true;
            }
            subtype = parents.get(subtype);
        }
        return false;
    }

    @Override
    public Expression visitModuleDeclaration(ModuleDeclarationContext ctx) {
        String id = ctx.ID().getText();
        int line = ctx.ID().getSymbol().getLine();
        int column = ctx.ID().getSymbol().getCharPositionInLine() + 1;
        if (Character.toUpperCase(id.charAt(0)) != id.charAt(0)) {
            semanticErrors.add("Error at " + line + "," + column + ": module id `" + id + "` must begin with an uppercase letter");
        }
        if (modDecls.containsKey(id)) {
        	semanticErrors.add("Error at " + line + "," + column + ": module type `" + id + "` has already been declared");
        }
        modDecls.put(id, new HashMap<>());
        Module newModule = new Module(id);

        if (ctx.inherit() != null) {
        	TerminalNode superclassID = ctx.inherit().ID();
        	if (!modDecls.containsKey(superclassID.getText())) {
            	int superclassLine = superclassID.getSymbol().getLine();
            	int superclassColumn = superclassID.getSymbol().getCharPositionInLine() + 1;
        		semanticErrors.add("Error at " + superclassLine + "," + superclassColumn + ": super class `" + superclassID.getText() + "` has not been declared" );
        	}
            parents.put(id, superclassID.getText());
        }

        currModule = id;
        for (Variable_declarationContext varDecl : ctx.variable_declaration()) {
            Expression expr = this.visit(varDecl);
            newModule.variables.add((VariableDeclaration) expr);
        }
        for (Function_declarationContext funDecl : ctx.function_declaration()) {
            Expression expr = this.visit(funDecl);
            newModule.functions.add((FunctionDeclaration) expr);
        }

        currModule = null;
        return newModule;
    }

    @Override
    public Expression visitVariableDeclaration(VariableDeclarationContext ctx) {
        String id = ctx.ID().getText();
        String type = validateType(id, ctx.type());

        int line = ctx.ID().getSymbol().getLine();
        int column = ctx.ID().getSymbol().getCharPositionInLine() + 1;

        if (params != null && params.contains(id)) { // if more than 1 parameter declared with the same name
            semanticErrors.add("Error at " + line + "," + column + ": Variable `" + id + "` was already declared as a function parameter");
        }

        if (currModule != null) { // add variable to global list of variables, and the module's scope
        	if (modDecls.get(currModule).containsKey(id)) {
                semanticErrors.add("Error at " + line + "," + column + ": Variable `" + id + "` was already declared in module `" + currModule + "`");
        	}
            modDecls.get(currModule).put(id, type);
            id = currModule + "." + id;
        }

        if (vars.contains(id)) {
        	semanticErrors.add("Error at " + line + "," + column + ": Variable `" + id + "` was already declared");
        }

        vars.add(id);
        varTypes.put(id, type);

        return new VariableDeclaration(id, type);
    }

    @Override
    public Expression visitFunctionDeclaration(FunctionDeclarationContext ctx) {
        String id = ctx.ID().getText();
        FunctionDeclaration newFunc = new FunctionDeclaration(id);
        String type = null;
        if (ctx.return_type() != null) { // if function not void
            type = validateType(id, ctx.return_type().type());
        }

        for (ParamaterContext paramCtx : ctx.paramater()) {
            String paramId = paramCtx.ID().getText();
            int paramIdLine = paramCtx.ID().getSymbol().getLine();
            int paramIdColumn = paramCtx.ID().getSymbol().getCharPositionInLine() + 1;
            String paramType = validateType(paramId, paramCtx.type());

            if (newFunc.params.contains(paramId)) { // if more than 1 parameter declared with the same name
                semanticErrors.add("Error at " + paramIdLine + "," + paramIdColumn + ": Parameter " + paramId + " for function " + id + " has already been declared");
            }
            newFunc.params.add(paramId);
            newFunc.paramTypes.put(paramId, paramType);
        }

        // used to check if expressions in function body reference
        // function params that aren't declared in the body
        params = newFunc.params;
        paramTypes = newFunc.paramTypes;
        for (ParseTree child : ctx.body().children) {   // visit all declarations and expressions
            if (child instanceof Variable_declarationContext || child instanceof ExpressionContext) {
                newFunc.expressions.add(this.visit(child));
            }
        }

        if (currModule != null) { // add function to global list of variables, and the module's scope
            modDecls.get(currModule).put(id, type);
            id = currModule + "." + id + "()";
        }
        vars.add(id);
        varTypes.put(id, type);
        funcs.put(id, newFunc);

        params = null;
        paramTypes = null;
        return newFunc;
    }

    @Override
    public Expression visitVariableAssignment(VariableAssignmentContext ctx) {
        String id = ctx.nested_id().getText();
        Assignment assignVar = new Assignment(id);

        // a lone variable assignment (x = y) would default to evaluating y as arithmetic based on the grammar
        // explicitly check whether it is the case before visiting it normally
        String rhs = ctx.operation().getText();
        Expression value;
        if ("bool".equals(varTypes.get(rhs))) {
            value = new BooleanVariable(rhs);
        } else {
            value = this.visit(ctx.operation());
        }

        int line = ctx.nested_id().getStart().getLine();
        int column = ctx.nested_id().getStart().getCharPositionInLine() + 1;
        String declaredType = resolveType(id);
        if (declaredType == null) {
            semanticErrors.add("Error at " + line + "," + column + ": variable `" + id + "` has not been declared");
        } else if (value instanceof ArithmeticOperation && !declaredType.equals("int")) {
            semanticErrors.add("Error at " + line + "," + column + ": type mismatch, trying to assign an int to a boolean");
        } else if ((value instanceof LogicalOperation) && !declaredType.equals("bool")) {
            semanticErrors.add("Error at " + line + "," + column + ": type mismatch, trying to assign a boolean to an int");
        }
        assignVar.value = value;

        return assignVar;
    }

    @Override
    public Expression visitParenthesizedArithmetic(ParenthesizedArithmeticContext ctx) {
        return this.visit(ctx.getChild(1));
    }

    @Override
    public Expression visitNegative(NegativeContext ctx) {
        return new Negative((ArithmeticOperation) this.visit(ctx.getChild(1)));
    }

    @Override
    public Expression visitMultiplicationDivision(MultiplicationDivisionContext ctx) {
        ArithmeticOperation left = (ArithmeticOperation) this.visit(ctx.getChild(0));
        ArithmeticOperation right = (ArithmeticOperation) this.visit(ctx.getChild(2));
        BinaryArithmetic muldiv = new BinaryArithmetic(left, right);
        muldiv.operator = ctx.mul_div_operator().getText();
        return muldiv;
    }

    @Override
    public Expression visitAdditionSubtraction(AdditionSubtractionContext ctx) {
        ArithmeticOperation left = (ArithmeticOperation) this.visit(ctx.getChild(0));
        ArithmeticOperation right = (ArithmeticOperation) this.visit(ctx.getChild(2));
        BinaryArithmetic addsub = new BinaryArithmetic(left, right);
        addsub.operator = ctx.add_sub_operator().getText();
        return addsub;
    }

    @Override
    public Expression visitIntegerLiteral(IntegerLiteralContext ctx) {
        return new IntegerLiteral(Integer.parseInt(ctx.NUM().getText()));
    }

    @Override
    public Expression visitIntegerVariable(IntegerVariableContext ctx) {
        String id = ctx.getText();
        String type = resolveType(id);
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine() + 1;

        if (type == null) {
            semanticErrors.add("Error at " + line + "," + column + ": variable `" + id + "` has not been declared");
        } else if (!type.equals("int")) {
            semanticErrors.add("Error at " + line + "," + column + ": type mismatch, trying to assign a boolean to an int");
        }
        return new IntegerVariable(ctx.getText());
    }

    @Override
    public Expression visitParenthesizedLogical(ParenthesizedLogicalContext ctx) {
        return this.visit(ctx.getChild(1));
    }

    @Override
    public Expression visitNegation(NegationContext ctx) {
        return new Negation((LogicalOperation) this.visit(ctx.getChild(1)));
    }

    @Override
    public Expression visitConjunction(ConjunctionContext ctx) {
        LogicalOperation left = (LogicalOperation) this.visit(ctx.getChild(0));
        LogicalOperation right = (LogicalOperation) this.visit(ctx.getChild(2));
        BinaryLogical binlog = new BinaryLogical(left, right);
        binlog.operator = ctx.getChild(1).getText();
        return binlog;
    }

    @Override
    public Expression visitDisjunction(DisjunctionContext ctx) {
        LogicalOperation left = (LogicalOperation) this.visit(ctx.getChild(0));
        LogicalOperation right = (LogicalOperation) this.visit(ctx.getChild(2));
        BinaryLogical binlog = new BinaryLogical(left, right);
        binlog.operator = ctx.getChild(1).getText();
        return binlog;
    }

    @Override
    public Expression visitImplication(ImplicationContext ctx) {
        LogicalOperation left = (LogicalOperation) this.visit(ctx.getChild(0));
        LogicalOperation right = (LogicalOperation) this.visit(ctx.getChild(2));
        BinaryLogical binlog = new BinaryLogical(left, right);
        binlog.operator = ctx.getChild(1).getText();
        return binlog;
    }

    @Override
    public Expression visitBiconditional(BiconditionalContext ctx) {
        LogicalOperation left = (LogicalOperation) this.visit(ctx.getChild(0));
        LogicalOperation right = (LogicalOperation) this.visit(ctx.getChild(2));
        BinaryLogical binlog = new BinaryLogical(left, right);
        binlog.operator = ctx.getChild(1).getText();
        return binlog;
    }

    @Override
    public Expression visitRelationalOperation(RelationalOperationContext ctx) {
        ArithmeticOperation left = (ArithmeticOperation) this.visit(ctx.getChild(0));
        ArithmeticOperation right = (ArithmeticOperation) this.visit(ctx.getChild(2));
        BinaryRelational binrel = new BinaryRelational(left, right);
        binrel.operator = ctx.relational_operator().getText();
        return binrel;
    }

    @Override
    public Expression visitBooleanLiteral(BooleanLiteralContext ctx) {
        return new BooleanLiteral(Boolean.parseBoolean(ctx.BOOL().getText()));
    }

    @Override
    public Expression visitBooleanVariable(BooleanVariableContext ctx) {
        String id = ctx.getText();
        String type = resolveType(id);
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine();

        if (type == null) {
            semanticErrors.add("Error at " + line + "," + column + ": variable `" + id + "` has not been declared");
        } else if (!type.equals("bool")) {
            semanticErrors.add("Error at " + line + "," + column + ": type mismatch, trying to assign an int to a boolean");
        }
        return new BooleanVariable(ctx.getText());
    }

    @Override
    public Expression visitConditional(ConditionalContext ctx) {
        Conditional cond = new Conditional();
        for (If_blockContext ifblock : ctx.if_block()) {
            cond.ifBlocks.add((IfBlock) this.visit(ifblock));
        }
        if (ctx.body() != null) {   // only if the "else" block exists
            List<Expression> expressions = new ArrayList<>();
            for (ParseTree child : ctx.body().children) {
                if (child instanceof Variable_declarationContext || child instanceof ExpressionContext) {
                    expressions.add(this.visit(child));
                }
            }
            cond.ifBlocks.add(new IfBlock(new BooleanLiteral(true), expressions));
        }

        return cond;
    }

    @Override
    public Expression visitIfBlock(IfBlockContext ctx) {
        LogicalOperation guard = (LogicalOperation) this.visit(ctx.getChild(2));
        List<Expression> expressions = new ArrayList<>();
        for (int i = 0; i < ctx.getChild(4).getChildCount(); i++) {
            ParseTree child = ctx.getChild(4).getChild(i);
            if (child instanceof Variable_declarationContext || child instanceof ExpressionContext) {
                expressions.add(this.visit(child));
            }
        }
        return new IfBlock(guard, expressions);
    }

    @Override
    public Expression visitFor(ForContext ctx) {
        List<ArithmeticOperation> loopParams = new ArrayList<>();
        for (Arithmetic_operationContext op : ctx.arithmetic_operation()) {
            loopParams.add((ArithmeticOperation) this.visit(op));   // instantiates the start, end, and step vars
        }

        For forloop = new For(loopParams.get(0), loopParams.get(1), loopParams.get(2));

        for (ParseTree child : ctx.body().children) {
            if (child instanceof Variable_declarationContext || child instanceof ExpressionContext) {
                forloop.expressions.add(this.visit(child));
            }
        }

        return forloop;
    }

    @Override
    public Expression visitWhile(WhileContext ctx) {
        While whileloop = new While((LogicalOperation) this.visit(ctx.logical_operation()));

        for (ParseTree child : ctx.body().children) {
            if (child instanceof Variable_declarationContext || child instanceof ExpressionContext) {
                whileloop.expressions.add(this.visit(child));
            }
        }

        return whileloop;
    }

    @Override
    public Expression visitNewModule(NewModuleContext ctx) {
        String id = ctx.nested_id().getText();
        String type = ctx.ID().getText();
        String declaredType = resolveType(id);

        int idLine = ctx.nested_id().getStart().getLine();
        int idColumn = ctx.nested_id().getStart().getCharPositionInLine() + 1;
        int typeLine = ctx.ID().getSymbol().getLine();
        int typeColumn = ctx.ID().getSymbol().getCharPositionInLine() + 1;

        if (!modDecls.containsKey(type)) {
            semanticErrors.add("Error at " + typeLine + "," + typeColumn + 1 + ": module type `" + type + "` has not been declared");
        } else if (declaredType == null) {
            semanticErrors.add("Error at " + idLine + "," + idColumn + 1 + ": variable `" + id + "` has not been declared");
        } else if (!isSubtype(type, declaredType)) {
            semanticErrors.add("Error at " + idLine + "," + idColumn + 1 + ": type mismatch, cannot assign module `" + type + "` to a variable of type `" + declaredType + "`");
        }
        return new ModuleVariable(id, type);
    }

    // @Override
    // public Expression visitFunctionCall(FunctionCallContext ctx) {
    //     if (ctx.ne)
    //
    //
    // 	return null;
    // }

}
