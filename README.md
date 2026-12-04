# das2java-test

Test harness for [das2java](https://github.com/das-developers/das2java), the
Java das2 plotting and stream handling library.  das2java has always been
built as part of some larger application and has no project of its own to
build and test from.  This repository supplies one.

The current use is development of das3 stream support.  The reference for
what a legal das3 stream contains is the set of schema files in
[das2C](https://github.com/das-developers/das2C/tree/master/schema).

## Layout

| Path         | Contents                                                |
|--------------|---------------------------------------------------------|
| `das2java/`  | The library, as a git submodule                         |
| `test/`      | JUnit 4 tests                                           |
| `examples/`  | Reference streams copied from das2C, see its README     |
| `src/`       | Harness programs                                        |
| `nbproject/` | NetBeans Ant project that ties the above together       |

## Getting the code

```bash
git clone --recurse-submodules <this repository>
```

or, in an existing clone, `git submodule update --init`.

## Building and running tests

This is a NetBeans Ant project, as are the five projects inside `das2java`.

1. In *Tools > Java Platforms* add a JDK named exactly `JDK 11 (System)`.
   The harness refers to its platform by that name.  The das2java projects
   as committed upstream ask for `JDK 8 (System)`; register a JDK under that
   name as well, or re-point them under each project's *Properties > Libraries*.
2. *File > Open Project* and pick the top directory of this repository.
3. *Build* (F11) builds the five das2java jars and then the harness.
4. *Test Project* (Alt-F6) runs everything under `test/`.

## Checking what das2java can read

After a build, `ReadCheck` reports whether das2java reads each stream it is
given, one line per file:

```bash
java -jar dist/das2java-test.jar examples/*.d2s examples/*.d2t
java -jar dist/das2java-test.jar -h
```
