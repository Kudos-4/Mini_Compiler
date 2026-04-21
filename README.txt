================================================================================
  Mini Compiler -- README
================================================================================

OVERVIEW
--------
This is a Mini-C compiler front-end implemented in Java. It consists of three
components that run in sequence:

  1. Lexer          (Lex.java)             -- tokenizes the source file
  2. Parser         (table_parser.java)    -- builds a parse tree
  3. Semantic Analyzer (SemanticAnalyzer.java) -- checks for semantic errors

The main entry point is table_parser.java, which orchestrates all three
components and produces the full output defined in section 3.4 of the spec.


--------------------------------------------------------------------------------
REQUIREMENTS
--------------------------------------------------------------------------------
  - Java Development Kit (JDK) 8 or higher
  - All three .java files must be compiled together (they reference each other)


--------------------------------------------------------------------------------
HOW TO COMPILE
--------------------------------------------------------------------------------
From the project root directory, compile all source files at once:

  javac src/Lex.java src/SemanticAnalyzer.java src/table_parser.java

Or using a wildcard (on systems that support it):

  javac src/*.java

Compiled .class files will be placed in the src/ directory.


--------------------------------------------------------------------------------
HOW TO RUN
--------------------------------------------------------------------------------
Run the compiler on a single file from the project root:

  java -cp src table_parser

The program will prompt:

  Enter the name of the file:

Enter the path to a Mini-C source file (e.g., tests/test1_no_errors.txt) and
press Enter.

Run the automated test suite (all 5 tests, no input required):

  java -cp src TestRunner

TestRunner runs every test file automatically, prints the full compiler output
for each, and ends with a PASS / FAIL result per test and an overall summary.


--------------------------------------------------------------------------------
OUTPUT FORMAT
--------------------------------------------------------------------------------
The compiler produces five sections in order:

  1. Token Stream       -- one token per line: Line<L>: Col<C> <TYPE> <value>
                          Lexical errors appear here inline as they are found.
  2. Parse Tree         -- indented tree using box-drawing characters
  3. Symbol Table       -- all declared symbols with type and scope level
  4. Semantic Errors    -- undeclared variables, duplicate declarations,
       / Warnings          type mismatch warnings
  5. Summary            -- counts of tokens, lexical errors, syntax errors,
                          semantic errors, warnings, and total errors


--------------------------------------------------------------------------------
TEST FILES  (in tests/)
--------------------------------------------------------------------------------

  test1_no_errors.txt
      The factorial example from the project spec (section 9).
      Expected: no errors of any kind. Full parse tree and symbol table.

  test2_lexical_errors.txt
      Valid program structure with two unrecognized characters (@ and #)
      on their own lines. These are reported and skipped by the lexer.
      Expected: 2 lexical errors, 0 syntax errors, 0 semantic errors.

  test3_syntax_errors.txt
      Valid tokens but two missing semicolons.
      Expected: 0 lexical errors, syntax errors reported at missing ;.

  test4_semantic_errors.txt
      Exercises all three required semantic checks:
        - Type mismatch warning  (int x = "hello")
        - Undeclared variable    (using z before declaring it)
        - Duplicate declaration  (int x declared twice in same scope)
      Expected: 0 lexical/syntax errors, 2 semantic errors, 1 warning.

  test5_if_while.txt
      A clean program using while loop and if/else control flow.
      Expected: no errors of any kind. Parse tree shows while_stmt and if_stmt.

Each test has a corresponding _expected_output.txt file documenting the
anticipated output for that test case.


--------------------------------------------------------------------------------
PROJECT STRUCTURE
--------------------------------------------------------------------------------

  Mini_Compiler/
  |-- src/
  |   |-- Lex.java                 Lexical analyzer
  |   |-- table_parser.java        Parser + main entry point
  |   |-- SemanticAnalyzer.java    Semantic checker
  |-- tests/
  |   |-- test1_no_errors.txt
  |   |-- test1_expected_output.txt
  |   |-- test2_lexical_errors.txt
  |   |-- test2_expected_output.txt
  |   |-- test3_syntax_errors.txt
  |   |-- test3_expected_output.txt
  |   |-- test4_semantic_errors.txt
  |   |-- test4_expected_output.txt
  |   |-- test5_if_while.txt
  |   |-- test5_expected_output.txt
  |-- README.txt
  |-- MiniCompiler_Project_Requirements(1).pdf

================================================================================
