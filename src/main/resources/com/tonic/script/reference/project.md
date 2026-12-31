# The Project: project

```js
log(project.classCount() + " classes, " + project.methodCount() + " methods");

project.findMethods({name: "get*", static: false}).forEach((method) => log(method.fullName));

project.findClasses({package: "com.example*", implements: "java.lang.Runnable"}).forEach((type) => {
    log(type.className, type.getMethods().length);
});

for (let user of project.findUsages("com/example/Service.process")) {
    log("used by", user.fullName);
}
```

| Function | What it gives |
|---|---|
| `classCount()`, `methodCount()` | How many there are |
| `getClasses()` | All classes |
| `getClass(name)` | A class by its full or simple name, or null |
| `getMethod(class, name)` | A method, or null; the descriptor can follow the name |
| `getPackages()` | The names of all packages |
| `getClassesInPackage(name)` | The classes directly in a package |
| `forEachClass(function)`, `forEachMethod(function)`, `forEachField(function)` | Calls the function for every one |
| `findClasses(filter)` | Classes by `name`, `package`, `access`, `extends` and `implements`, or those a function gives true for |
| `findMethods(filter)` | Methods by `name`, `access`, `static` and `returns`, a descriptor, or those a function gives true for |
| `findAnnotated(annotation)` | Classes, methods and fields with an annotation |
| `findUsages(target)` | The methods and classes that use a class, method or field |

| Object | Members |
|---|---|
| Class | `name`, `className`, `fullName`, `package`, `superClass`, `interfaces`, `accessFlags`, `isPublic`, `isAbstract`, `isInterface`, `isEnum`, `methodCount`, `fieldCount`, `getMethods()`, `getFields()` |
| Method | `name`, `desc`, `signature`, `fullName`, `className`, `accessFlags`, `isPublic`, `isStatic`, `isPrivate`, `isAbstract`, `isNative`, `hasCode`; with code also `maxStack`, `maxLocals` and `codeLength` |
| Field | `name`, `desc`, `fullName`, `className`, `accessFlags`, `isPublic`, `isStatic`, `isPrivate`, `isFinal` |

All three have `type`, which is `class`, `method` or `field`.
