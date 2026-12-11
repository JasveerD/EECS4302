grammar Expr;

@header {
    package antlr;
}

prog: (module_declaration)* (function_declaration)* 'main' '{' (variable_declaration|expression)* '}' EOF #Program
    ;

any_statement: module_declaration
    | variable_declaration
    | expression
    | operation
    ;

// you can only declare variables in a module, all assignments occur in the main method
module_declaration: 'module' ID (inherit)? '{' (variable_declaration)* (function_declaration)* '}' #ModuleDeclaration
    ;

inherit: 'inherits' ID;

// variables can be assigned a 'module' type as well
variable_declaration: 'var' ID type  #VariableDeclaration
    ;

type: 'int' | 'bool' | ID
    ;


expression: variable_assignment
    | new_module
    | conditional
    | loop
    | function_call
    | super_call
    ;

operation: nested_id        #LoneVariable
    | cast                  #CastExpression
    | arithmetic_operation  #ArithmeticOperation
    | logical_operation     #LogicalOperation
    ;

// visitNegative will be treated as a special case of Subtraction
arithmetic_operation: '(' arithmetic_operation ')'                  #ParenthesizedArithmetic
    | '-' arithmetic_operation                                      #Negative
    | arithmetic_operation mul_div_operator  arithmetic_operation   #MultiplicationDivision
    | arithmetic_operation add_sub_operator arithmetic_operation    #AdditionSubtraction
    | NUM                                                           #IntegerLiteral
    | nested_id                                                     #IntegerVariable
    ;

mul_div_operator: '*' | '/'
    ;

add_sub_operator: '+' | '-'
    ;

logical_operation: '(' logical_operation ')'    #ParenthesizedLogical
    | '!' logical_operation                     #Negation
    | logical_operation '&&' logical_operation  #Conjunction
    | logical_operation '||' logical_operation  #Disjunction
    | logical_operation '->' logical_operation  #Implication
    | logical_operation '<=>' logical_operation #Biconditional
    | relational_operation                      #RelationalOperationDeclaration
    | nested_id 'instanceof' type               #InstanceOf
    | BOOL                                      #BooleanLiteral
    | nested_id                                 #BooleanVariable
    ;

relational_operation: arithmetic_operation relational_operator arithmetic_operation #RelationalOperation
    ;

relational_operator: '==' | '!=' | '<=' | '>=' | '<' | '>'
    ;

variable_assignment: nested_id '=' (operation|function_call)    #VariableAssignment
    ;

new_module: nested_id '=' 'new' '(' ID ')'      #NewModule
    ;

// used to retrieve variables from module variables (like class attributes in Java)
nested_id: ID ('.' ID)*
    ;

conditional: if_block ('else' if_block)* ('else' body)?
    ;

if_block: 'if' '(' any_statement ')' body   #IfBlock
    ;

body: '{' (variable_declaration|expression)* '}'
    ;

loop: for | while
    ;

// takes a starting number, an ending number, and an increment/decrement value
for: 'for' '(' any_statement ';' any_statement ';' any_statement ')' body
    ;

while: 'while' '(' any_statement ')'  body
    ;

// if return type is omitted, assume function returns void/null
function_declaration: 'fn' ID '(' (paramater)* ')' (return_type)? func_body #FunctionDeclaration
    ;

paramater: ID ':' type
    ;

return_type: '->' type
    ;

func_body: '{' (variable_declaration|expression)* return_statement? '}'
    ;

return_statement: 'return' operation   #ReturnStatement
    ;

function_call: nested_id '(' (nested_id)* ')'  #FunctionCall
    ;

cast: nested_id 'as' type
    ;

super_call: 'super' '(' ')'    #SuperCall
    ;

BOOL: 'true' | 'false';
ID:[a-zA-Z][a-zA-Z0-9_]*;
NUM: '0' | [1-9][0-9]*;
COMMENT: '%' ~[\r\n]* ->skip;
WS: [ \t\n\r]+ -> skip;
