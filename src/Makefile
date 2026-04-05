JAVAC = javac
JAVA = java

# Makefile este în src/, deci:
SRC_DIR = .
BIN_DIR = ../out
LIB_DIR = ../lib

# Clasa ta principală
MAIN_CLASS = Tema1

# toate fișierele .java din acest folder (src/)
SOURCES = $(shell find $(SRC_DIR) -name '*.java')

# classpath pentru compilare și rulare
CLASSPATH_COMPILE = $(LIB_DIR)/*
CLASSPATH_RUN = $(LIB_DIR)/*:$(BIN_DIR)

.PHONY: clean build run

clean:
	rm -rf $(BIN_DIR)
	rm -f *.txt
build:
	@mkdir -p $(BIN_DIR)
	$(JAVAC) -cp "$(CLASSPATH_COMPILE)" -d $(BIN_DIR) $(SOURCES)

run: build
	$(JAVA) -cp "$(CLASSPATH_RUN)" $(MAIN_CLASS) $(ARGS)
