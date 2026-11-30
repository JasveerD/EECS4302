Run Instructions
=================
After exporting the project as a runnable .jar file, run the compiler by executing:
  java -jar <jar-file-name>.jar tests/input-<number>.txt

Example:
  java -jar my-compiler.jar tests/input-1.txt

The compiler will produce the corresponding output file in the tests/ directory.


Example Runs
=============
Each input file produces a matching output HTML file:

  input-1.txt  ->  output-1.html   (Milestone 1: modules, variable declarations/assignments, conditionals, for/while loops)
  input-2.txt  ->  output-2.html   (Milestone 1: arithmetic/relational/logical expressions, nested ids, module variables)
  input-3.txt  ->  output-3.html   (Milestone 1: logical operators, nested conditionals, nested loops, empty bodies)
  input-4.txt  ->  output-4.html   (Milestone 2: deep inheritance chain, module-typed fields, function declarations, nested new())
  input-5.txt  ->  output-5.html   (Milestone 2: polymorphic assignment - subtype assigned to supertype variable)
  input-6.txt  ->  output-6.html   (Milestone 2: instanceof checks, conditional branching on runtime type)
  input-7.txt  ->  output-7.html   (Milestone 2: type casting - valid downcasts, invalid cast errors)
  input-8.txt  ->  output-8.html   (Milestone 2: type errors - undeclared superclass, supertype-to-subtype assignment, type mismatches, function calls)


AI Declaration
===============
Some generative AI (Claude) was used to assist with:
- The HTML output generation code (HtmlGenerator.java)
- Generating some of the test case input files
- Debugging and fixing compilation issues
All semantic analysis logic (type checking, inheritance hierarchy walking, instanceof/cast validation)
was designed and implemented by the team.
