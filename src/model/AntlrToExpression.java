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
    private Map<String, String> parents;    // maps a module to its parent

    // these are used to keep track of scope
    private String currModule;
    private FunctionDeclaration currFunc;

    public AntlrToExpression(List<String> semanticErrors) {
        this.vars = new ArrayList<>();
        this.varTypes = new HashMap<>();
        this.semanticErrors = semanticErrors;
        this.modDecls = new HashMap<>();
        this.funcs = new HashMap<>();
        this.parents = new HashMap<>();
        this.currModule = null;
        this.currFunc = null;
    }

    private String typeOf(Expression value) {
        if (value instanceof ModuleVariable) return ((ModuleVariable) value).type;
        if (value instanceof FunctionCall) return ((FunctionCall) value).returnType;
        if (value instanceof ArithmeticOperation) return "int";
        if (value instanceof LogicalOperation) return "bool";
        if (value instanceof Cast) return ((Cast) value).type;
        return null;
    }

    private String validateType(TypeContext typeToken) {
        String type = null;
        if (typeToken.ID() != null) { // returning module type, instead of int/bool
            if (!modDecls.containsKey(typeToken.ID().getText())) { // if module type hasn't been declared
                int line = typeToken.ID().getSymbol().getLine();
                int column = typeToken.ID().getSymbol().getCharPositionInLine() + 1;
                semanticErrors.add("Error at " + line + "," + column + ": Invalid type `" + typeToken.getText() + "`");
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
        // if variable id is a function parameter, assign it the type from the declared parameter, otherwise search for it in the main function's list of variables
        if (currFunc != null && currFunc.paramTypes.containsKey(parts[0])) {
            type = currFunc.paramTypes.get(parts[0]);
        } else if (currFunc != null && currFunc.locals.containsKey(parts[0])) {
            type = currFunc.locals.get(parts[0]);
        } else {
            type = varTypes.get(parts[0]);
        }
        // if variables haven't been declared as a function parameter, but you are checking insed a module declaration, check if the variable has been declared as a module attribute
        if (type == null && currModule != null) {
            String mod = currModule;
            Set<String> seen = new HashSet<>();
            while (mod != null && type == null && seen.add(mod)) {
                Map<String, String> decls = modDecls.get(mod);
                if (decls != null) {
                    type = decls.get(parts[0]);
                }
                mod = parents.get(mod);
            }
        }

        // for each segment of the nested id
        for (int i = 1; i < parts.length && type != null; i++) {
            String found = null;
            Set<String> seen = new HashSet<>();
            // look for the field in this module, then in each parent module
            while (type != null && found == null && seen.add(type)) {
                // retrieve the list of declared variables within the module "type"
                // if the module exists, let found equal the variable/module type of the current ID segment (parts[i]) from that module type
                Map<String, String> decls = modDecls.get(type);
                if (decls != null) {
                    found = decls.get(parts[i]);
                }
                // assign type to be its module type superclass and search for the ID segment parts[i] in that scope if not found in current scope of module "type"
                type = parents.get(type);
            }
            type = found;
        }
        return type;
    }

    private boolean isSubtype(String subtype, String supertype) {
        // prevents against circular inheritance
        Set<String> seen = new HashSet<>();
        while (subtype != null && seen.add(subtype)) {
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
        String type = validateType(ctx.type());

        int line = ctx.ID().getSymbol().getLine();
        int column = ctx.ID().getSymbol().getCharPositionInLine() + 1;

        if (currFunc != null && currFunc.params.contains(id)) { // if more than 1 parameter declared with the same name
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

        if (currFunc != null) {
            if (currFunc.params.contains(id) || currFunc.locals.containsKey(id)) {
                semanticErrors.add("Error at " + line + "," + column + ": Variable `" + id + "` was already declared in function `" + currFunc.id + "`");
            }
            currFunc.locals.put(id, type);
        }
        return new VariableDeclaration(id, type);
    }

    @Override
    public Expression visitFunctionDeclaration(FunctionDeclarationContext ctx) {
        String id = ctx.ID().getText();
        FunctionDeclaration newFunc = new FunctionDeclaration(id);
        if (ctx.return_type() != null) { // if function not void
            newFunc.returnType = validateType(ctx.return_type().type());
        } else {
            newFunc.returnType = "void";
        }

        for (ParamaterContext paramCtx : ctx.paramater()) {
            String paramId = paramCtx.ID().getText();
            int paramIdLine = paramCtx.ID().getSymbol().getLine();
            int paramIdColumn = paramCtx.ID().getSymbol().getCharPositionInLine() + 1;
            String paramType = validateType(paramCtx.type());

            if (newFunc.params.contains(paramId)) { // if more than 1 parameter declared with the same name
                semanticErrors.add("Error at " + paramIdLine + "," + paramIdColumn + ": Parameter " + paramId + " for function " + id + " has already been declared");
            }
            newFunc.params.add(paramId);
            newFunc.paramTypes.put(paramId, paramType);
        }

        // add function to global list of variables, and the module's scope
        if (currModule != null) {
            modDecls.get(currModule).put(id, newFunc.returnType);
            id = currModule + "." + id + "()";
        } else {
            id = id + "()";
        }

        if (funcs.containsKey(id)) {
            int line = ctx.ID().getSymbol().getLine();
            int column = ctx.ID().getSymbol().getCharPositionInLine() + 1;
            semanticErrors.add("Error at " + line + "," + column + ": function `" + id + "` has already been declared");
        }
        vars.add(id);
        varTypes.put(id, newFunc.returnType);
        funcs.put(id, newFunc);

        // used to check if expressions in function body reference
        // function params that aren't declared in the body
        currFunc = newFunc;
        for (ParseTree child : ctx.func_body().children) {   // visit all declarations and expressions
            if (child instanceof Variable_declarationContext || child instanceof ExpressionContext) {
                newFunc.expressions.add(this.visit(child));
            }
        }

        if (ctx.func_body().return_statement() == null) {   // if no return statement
            if (!newFunc.returnType.equals("void")) {     // function not void
                int line = ctx.ID().getSymbol().getLine();
                int column = ctx.ID().getSymbol().getCharPositionInLine() + 1;
                semanticErrors.add("Error at " + line + "," + column + ": function `" + id + "` must return a value of type `" + newFunc.returnType + "`");
            }
        } else {
            int line = ctx.func_body().return_statement().getStart().getLine();
            int column = ctx.func_body().return_statement().getStart().getCharPositionInLine() + 1;
            if (newFunc.returnType.equals("void")) {
                semanticErrors.add("Error at " + line + "," + column + ": function `" + id + "` returns a value, but is declared as `void`");
            } else {
                ReturnStatementContext returnedStatement = (ReturnStatementContext) ctx.func_body().return_statement();
                String returnedStatementType = typeOf(this.visit(returnedStatement.operation()));
                if (!isSubtype(returnedStatementType, newFunc.returnType)) {
                    semanticErrors.add("Error at " + line + "," + column + ": function `" + id + "` has a return type of `" + newFunc.returnType + "`, but returns an expression of type `" + returnedStatementType + "`");
                }
            }
        }

        currFunc = null;
        return newFunc;
    }

    @Override
    public Expression visitVariableAssignment(VariableAssignmentContext ctx) {
        String id = ctx.nested_id().getText();
        int line = ctx.nested_id().getStart().getLine();
        int column = ctx.nested_id().getStart().getCharPositionInLine() + 1;
        Assignment assignVar = new Assignment(id);

        Expression value = (ctx.operation() != null)
                ? this.visit(ctx.operation())
                : this.visit(ctx.function_call());

        String declaredType = resolveType(id);
        String valueType = typeOf(value);
        if (declaredType == null) {
            semanticErrors.add("Error at " + line + "," + column + ": variable `" + id + "` has not been declared");
        } else if (valueType == null) {		// handle null value assignment
            semanticErrors.add("Error at " + line + "," + column + ": trying to assign variable of type `null` to variable of type `" + declaredType + "`");
        } else if (!declaredType.equals(valueType) && !isSubtype(valueType, declaredType)) {	// throw error if assigned value is not a subtype of declared variable
            semanticErrors.add("Error at " + line + "," + column + ": trying to assign variable of type `" + valueType + "` to variable of type `" + declaredType + "`");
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
            semanticErrors.add("Error at " + line + "," + column + ": type mismatch, trying to assign a non-int to an int");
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
        int column = ctx.getStart().getCharPositionInLine() + 1;

        if (type == null) {
            semanticErrors.add("Error at " + line + "," + column + ": variable `" + id + "` has not been declared");
        } else if (!type.equals("bool")) {
            semanticErrors.add("Error at " + line + "," + column + ": type mismatch, trying to assign a non-boolean to a boolean");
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
        Expression guard = this.visit(ctx.getChild(2));
        if (!(guard instanceof LogicalOperation)) {
            semanticErrors.add("Error at " + ctx.getStart().getLine() + "," + (ctx.getStart().getCharPositionInLine() + 1) + ": if statement condition must be a logical expression");
        } else {
            LogicalOperation logicalGuard = (LogicalOperation) guard;
            List<Expression> expressions = new ArrayList<>();
            for (int i = 0; i < ctx.getChild(4).getChildCount(); i++) {
                ParseTree child = ctx.getChild(4).getChild(i);
                if (child instanceof Variable_declarationContext || child instanceof ExpressionContext) {
                    expressions.add(this.visit(child));
                }
            }
            return new IfBlock(logicalGuard, expressions);
        }
        return new IfBlock(null, null);
    }

    @Override
    public Expression visitFor(ForContext ctx) {
        For forloop = new For();
        // for (Any_statementContext child : ctx.any_statement()) {
        //     loopParams.add((ArithmeticOperation) this.visit(op));   // instantiates the start, end, and step vars
        // }
        Expression initialization = this.visit(ctx.any_statement(0));
        if (!(initialization instanceof Assignment)) {
            int line = ctx.any_statement(0).getStart().getLine();
            int column = ctx.any_statement(0).getStart().getCharPositionInLine() + 1;
            semanticErrors.add("Error at " + line + "," + column + ": loop initialization must be a variable assignment");
        } else {
            forloop.initialization = (Assignment) initialization;
            String loopVariable = ((Assignment) initialization).id;
            String loopVarType = resolveType(loopVariable);
            if (loopVarType == null) {
                int line = ctx.any_statement(0).getStart().getLine();
                int column = ctx.any_statement(0).getStart().getCharPositionInLine() + 1;
                semanticErrors.add("Error at " + line + "," + column + ": variable `" + loopVariable + "` has not been declared");
            } else if (!loopVarType.equals("int")) {
                int line = ctx.any_statement(0).getStart().getLine();
                int column = ctx.any_statement(0).getStart().getCharPositionInLine() + 1;
                semanticErrors.add("Error at " + line + "," + column + ": loop counter must be an integer variable");
            } else {
                Expression condition = this.visit(ctx.any_statement(1));
                if (!(condition instanceof LogicalOperation)) {
                    int line = ctx.any_statement(0).getStart().getLine();
                    int column = ctx.any_statement(0).getStart().getCharPositionInLine() + 1;
                    semanticErrors.add("Error at " + line + "," + column + ": loop condition must be a logical expression");
                } else {
                    forloop.condition = (LogicalOperation) condition;
                    Expression iteration = this.visit(ctx.any_statement(2));
                    if (!(iteration instanceof Assignment)) {
                        int line = ctx.any_statement(2).getStart().getLine();
                        int column = ctx.any_statement(2).getStart().getCharPositionInLine() + 1;
                        semanticErrors.add("Error at " + line + "," + column + ": loop iteration must be a variable assignment");
                    } else {
                        int line = ctx.any_statement(2).getStart().getLine();
                        int column = ctx.any_statement(2).getStart().getCharPositionInLine() + 1;
                        if (!((Assignment) iteration).id.equals(loopVariable)) {
                            semanticErrors.add("Error at " + line + "," + column + ": loop iteration must use loop counter");
                        } else if (!(((Assignment) iteration).value instanceof ArithmeticOperation)) {
                            semanticErrors.add("Error at " + line + "," + column + ": loop counter must iterate using an arithmetic expression");
                        } else {
                            for (ParseTree child : ctx.body().children) {
                                if (child instanceof Variable_declarationContext || child instanceof ExpressionContext) {
                                    forloop.expressions.add(this.visit(child));
                                }
                            }

                            return forloop;
                        }
                    }
                }
            }
        }

        return new For();
    }

    @Override
    public Expression visitWhile(WhileContext ctx) {
        Expression guard = this.visit(ctx.any_statement());
        if (!(guard instanceof LogicalOperation)) {
            semanticErrors.add("Error at " + ctx.getStart().getLine() + "," + (ctx.getStart().getCharPositionInLine() + 1) + ": loop guard must be a logical expression");
        } else {
            LogicalOperation logicalGuard = (LogicalOperation) guard;
            While whileloop = new While(logicalGuard);
            for (ParseTree child : ctx.body().children) {
                if (child instanceof Variable_declarationContext || child instanceof ExpressionContext) {
                    whileloop.expressions.add(this.visit(child));
                }
            }
            return whileloop;
        }
        return new While(null);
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
            semanticErrors.add("Error at " + typeLine + "," + typeColumn + ": module type `" + type + "` has not been declared");
        } else if (declaredType == null) {
            semanticErrors.add("Error at " + idLine + "," + idColumn + ": variable `" + id + "` has not been declared");
        } else if (!isSubtype(type, declaredType)) {
            semanticErrors.add("Error at " + idLine + "," + idColumn + ": type mismatch, cannot assign module `" + type + "` to a variable of type `" + declaredType + "`");
        }

        return new ModuleVariable(id, type);
    }

    private String getFunctionType(String type, String name) {
        // prevents against circular nesting of attributes
        Set<String> seen = new HashSet<>();
        while (type != null && seen.add(type)) {
            String key = type + "." + name + "()";
            if (funcs.containsKey(key)) {
                return key;
            }
            type = parents.get(type);
        }
        return null;
    }

    @Override
    public Expression visitFunctionCall(FunctionCallContext ctx) {
        String nestedId = ctx.nested_id().get(0).getText();
        int nestedIdLine = ctx.nested_id().get(0).getStart().getLine();
        int nestedIdColumn = ctx.nested_id().get(0).getStart().getCharPositionInLine() + 1;
        String moduleName = null;
        String moduleType = null;
        String funcName = null;
        String fullFuncName = null;

        int dot = nestedId.lastIndexOf('.');
        if (dot == -1) {
            fullFuncName = funcs.containsKey(nestedId + "()") ? nestedId + "()" : null;
            if (fullFuncName == null) {
                semanticErrors.add("Error at " + nestedIdLine + "," + nestedIdColumn + ": Function `" + nestedId + "` has not been declared");
            }
        } else {
            // separate the nested ID into the last segment (function's name) and the rest (nested ID resulting in module variable)
            moduleName = nestedId.substring(0, dot);
            moduleType = resolveType(moduleName);
            funcName = nestedId.substring(dot + 1);
            if (moduleType == null) {
                semanticErrors.add("Error at " + nestedIdLine + "," + nestedIdColumn + ": Variable `" + moduleName + "` has not been declared");
            } else {
                // for function call m1.func1(), use the type of the module to search for the function in its scope and find its associated return type
                fullFuncName = getFunctionType(moduleType, funcName);   // in form of "<nestedID>.funcName()"
                if (fullFuncName == null) {
                    semanticErrors.add("Error at " + nestedIdLine + "," + nestedIdColumn + ": Function `" + funcName + "` has not been declared");
                }
            }
        }

        if (fullFuncName != null) {
            // bring the declared function into scope to compare arguments with declared parameters
            FunctionDeclaration funcDecl = funcs.get(fullFuncName);
            // subtract one from size because the function call's ID also uses a nested_id
            if (ctx.nested_id().size() - 1 != funcDecl.params.size()) {
                semanticErrors.add("Error at " + nestedIdLine + "," + nestedIdColumn + ": Number of arguments (" + (ctx.nested_id().size() - 1) + ") doesn't match number of declared parameters for function " + fullFuncName + " (" + funcDecl.params.size() + ")");
            } else {
                for (int i = 0; i < funcDecl.params.size(); i++) {
                    // nested_id of params have to be offset because of the function call's id
                    Nested_idContext arg = ctx.nested_id().get(i + 1);
                    int argLine = arg.getStart().getLine();
                    int argColumn = arg.getStart().getCharPositionInLine() + 1;
                    String argType = resolveType(arg.getText());
                    String param = funcDecl.params.get(i);
                    if (argType == null) {
                        semanticErrors.add("Error at " + argLine + "," + argColumn + ": Argument `" + arg.getText() + "` has not been declared");
                    } else {
                        String paramType = funcDecl.paramTypes.get(param);
                        if (!isSubtype(argType, paramType)) {
                            semanticErrors.add("Error at " + argLine + "," + argColumn + ": Argument `" + arg.getText() + "` of type `" + argType + "` doesn't match parameter `" + param + "` of type `" + paramType + "`");
                        }
                    }
                }
                return new FunctionCall(fullFuncName, funcDecl.returnType);
            }
        }

    	return new FunctionCall(null, null);
    }

    @Override
    public Expression visitLoneVariable(LoneVariableContext ctx) {
        String id = ctx.nested_id().getText();
        String type = resolveType(id);

        if (type == null) {
            int line = ctx.nested_id().getStart().getLine();
            int column = ctx.nested_id().getStart().getCharPositionInLine() + 1;
            semanticErrors.add("Error at " + line + "," + column + ": variable `" + id + "` has not been declared");
            return null;
        } else if (type.equals("int")) {
            return new IntegerVariable(id);
        } else if (type.equals("bool")) {
            return new BooleanVariable(id);
        }
        return new ModuleVariable(id, type);
    }

    @Override
    public Expression visitInstanceOf(InstanceOfContext ctx) {
        String id = ctx.nested_id().getText();
        int line = ctx.nested_id().getStart().getLine();
        int column = ctx.nested_id().getStart().getCharPositionInLine() + 1;
        String type = resolveType(id);

        if (type == null) {
            semanticErrors.add("Error at " + line + "," + column + ": variable `" + id + "` has not been declared");
        } else {
            String compareType = validateType(ctx.type());
            if (compareType != null) {
                // throw an error if the variable is not part of the same inheritance chain as the type
                if (!isSubtype(type, compareType) && !isSubtype(compareType, type)) {
                    semanticErrors.add("Error at " + line + "," + column + ": incompatible types `" + type + "` and `" + compareType + "`");
                } else {
                    // return true if the variable is equal to or a subtype of the listed type
                    if (isSubtype(type, compareType)) {
                        return new BooleanLiteral(true);
                    }
                }
            }
        }

        return new BooleanLiteral(false);
    }

    @Override
    public Expression visitSuperCall(SuperCallContext ctx) {
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine() + 1;

        if (currModule == null) {
            semanticErrors.add("Error at " + line + "," + column + ": super() can only be used inside a module");
            return new SuperCall(null);
        }

        String parentType = parents.get(currModule);
        if (parentType == null) {
            semanticErrors.add("Error at " + line + "," + column + ": super() called in module `" + currModule + "` which has no parent");
            return new SuperCall(null);
        }

        if (!modDecls.containsKey(parentType)) {
            semanticErrors.add("Error at " + line + "," + column + ": parent module `" + parentType + "` has not been declared");
            return new SuperCall(null);
        }

        return new SuperCall(parentType);
    }

    @Override
    public Expression visitCast(CastContext ctx) {
        String id = ctx.nested_id().getText();
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine() + 1;
        String castType = validateType(ctx.type());
        String variableType = resolveType(id);

        if (variableType == null) {
            semanticErrors.add("Error at " + line + "," + column + ": variable `" + id + "` has not been declared");
        } else if (castType != null && !isSubtype(castType, variableType) && !isSubtype(variableType, castType)) {
            semanticErrors.add("Error at " + line + "," + column + ": cannot cast `" + id + "` of type `" + variableType + "` to unrelated type `" + castType + "`");
        }
        return new Cast(id, castType);
    }

}
