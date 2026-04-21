# Mini-C Compiler Front-End

A three-stage compiler front-end for a C-like language implemented in Java. Covers lexical analysis, parsing, and semantic analysis — the complete front-end of a compiler pipeline.

> **Note on AI assistance:** This project was completed with AI assistance (Claude) as explicitly required by the course specification. Per the assignment, the AI workflow — every prompt, decision, and correction — was documented throughout development. The final implementation, test cases, and design decisions were reviewed, directed, and verified by the author. Using and critically evaluating AI tools responsibly was a graded component of the assignment (40% of the project grade).

## Overview

The compiler processes Mini-C source files through three sequential stages:

1. **Lexer** (`Lex.java`) — Tokenizes the source file, reporting unrecognized characters as lexical errors inline
2. **Parser** (`table_parser.java`) — Builds a full parse tree rendered with Unicode box-drawing characters
3. **Semantic Analyzer** (`SemanticAnalyzer.java`) — Checks for undeclared variables, duplicate declarations, and type mismatches; outputs a complete symbol table

## Output Format

Running the compiler produces five sections:

```
1. Token Stream     — Line<L>: Col<C>  <TYPE>  <value>
2. Parse Tree       — Indented tree with box-drawing characters
3. Symbol Table     — All declared symbols with type and scope level
4. Semantic Errors  — Undeclared variables, duplicate declarations, type-mismatch warnings
5. Summary          — Counts of tokens, lexical errors, syntax errors, semantic errors, warnings
```

## Getting Started

### Requirements

- Java Development Kit (JDK) 8 or higher

### Compile

```bash
javac src/Lex.java src/SemanticAnalyzer.java src/table_parser.java
```

### Run (interactive)

```bash
java -cp src table_parser
# Enter the name of the file: tests/test1_no_errors.txt
```

### Run automated test suite

```bash
java -cp src TestRunner
```

`TestRunner` executes all five test files automatically and prints a PASS/FAIL summary.

## Test Suite

| Test File | Description | Expected Result |
|-----------|-------------|-----------------|
| `test1_no_errors.txt` | Factorial example (from spec §9) | No errors, full parse tree + symbol table |
| `test2_lexical_errors.txt` | Valid structure with `@` and `#` tokens | 2 lexical errors, 0 others |
| `test3_syntax_errors.txt` | Valid tokens, two missing semicolons | Syntax errors at missing `;` |
| `test4_semantic_errors.txt` | Type mismatch, undeclared variable, duplicate declaration | 2 semantic errors, 1 warning |
| `test5_if_while.txt` | Clean program with `while` and `if/else` | No errors, parse tree shows control flow nodes |

Each test has a corresponding `_expected_output.txt` for regression comparison.

## Project Structure

```
Mini_Compiler/
├── src/
│   ├── Lex.java                 # Lexical analyzer
│   ├── table_parser.java        # Parser + main entry point
│   └── SemanticAnalyzer.java    # Semantic checker
├── tests/
│   ├── test1_no_errors.txt
│   ├── test1_expected_output.txt
│   ├── test2_lexical_errors.txt
│   ├── test2_expected_output.txt
│   ├── test3_syntax_errors.txt
│   ├── test3_expected_output.txt
│   ├── test4_semantic_errors.txt
│   ├── test4_expected_output.txt
│   ├── test5_if_while.txt
│   └── test5_expected_output.txt
└── README.md
```

## Language Features Supported

- Variable declarations (`int`, `float`, `string`)
- Assignment statements
- Arithmetic expressions
- `if` / `else` control flow
- `while` loops
- Function definitions and calls
- Nested scopes (scope-level tracking in symbol table)

## Tech Stack

| Tool | Purpose |
|------|---------|
| Java | Core implementation language |
| JDK standard library | File I/O, Scanner, data structures |

## Author

Jason Ramirez Medina — Computer Science / Finance / Mathematics  
University of South Carolina Upstate
