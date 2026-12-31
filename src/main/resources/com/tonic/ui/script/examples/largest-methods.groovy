// @name: List the Largest Methods

project.classes
    .collectMany { it.methods }
    .collect { [it.instructionCount, it] }
    .sort { -it[0] }
    .take(20)
    .each { count, method -> println "${count} instructions  ${method.className}.${method.name}${method.descriptor}" }
