package com.tonic.script.bridge;

import com.tonic.model.ProjectModel;
import com.tonic.script.engine.ScriptException;
import com.tonic.script.engine.ScriptObject;
import com.tonic.script.engine.ScriptValue;
import com.tonic.util.DescriptorParser;
import com.tonic.yabr.analysis.ssa.cfg.IRBlock;
import com.tonic.yabr.analysis.ssa.cfg.IRMethod;
import com.tonic.yabr.analysis.ssa.ir.IRInstruction;
import com.tonic.yabr.analysis.ssa.ir.InvokeInstruction;
import com.tonic.yabr.analysis.ssa.ir.NewArrayInstruction;
import com.tonic.yabr.analysis.ssa.ir.NewInstruction;
import com.tonic.yabr.analysis.ssa.ir.TypeCheckInstruction;
import com.tonic.yabr.analysis.ssa.value.SSAValue;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** Tells scripts the types of the values in one method. */
public final class TypeBridge extends AbstractBridge
{

    private final ProjectReferences references;
    private IRMethod method;

    /**
     * Creates the bridge.
     *
     * @param project the project
     */
    public TypeBridge(ProjectModel project)
    {
        super("types");
        this.references = new ProjectReferences(project);
    }

    @Override
    protected void addMembers(ScriptObject object)
    {
        object.function("analyze", wanted ->
        {
            method = references.lift(wanted);
            return true;
        });
        object.function("getReturnType", () -> DescriptorParser.formatReturnType(method().getDescriptor()));
        object.function("getParameterTypes", this::getParameterTypes);
        object.function("getVariables", () -> values().map(IrNodes::wrap).collect(Collectors.toList()));
        object.function("getType", this::getType);
        object.function("findByType", this::findByType);
        object.function("findCasts", () -> find(TypeCheckInstruction.class, TypeCheckInstruction::isCast));
        object.function("findInstanceOf", () -> find(TypeCheckInstruction.class, TypeCheckInstruction::isInstanceOf));
        object.function("findAllocations", () -> find(IRInstruction.class, made -> made instanceof NewInstruction || made instanceof NewArrayInstruction));
        object.function("getInvocationReturnTypes", () -> instructions().filter(InvokeInstruction.class::isInstance).map(InvokeInstruction.class::cast).map(TypeBridge::wrapCall).collect(Collectors.toList()));
    }

    private IRMethod method()
    {
        if (method == null)
        {
            throw new ScriptException("Call types.analyze with a method first");
        }
        return method;
    }

    private Stream<IRInstruction> instructions()
    {
        return method().getBlocks().stream().map(IRBlock::getAllInstructions).flatMap(List::stream);
    }

    private Stream<SSAValue> values()
    {
        return Stream.concat(method().getParameters().stream(), instructions().map(IRInstruction::getResult).filter(Objects::nonNull)).distinct();
    }

    private <T extends IRInstruction> List<ScriptObject> find(Class<T> kind, Predicate<T> wanted)
    {
        return instructions().filter(kind::isInstance).map(kind::cast).filter(wanted).map(IrNodes::wrap).collect(Collectors.toList());
    }

    private List<ScriptObject> getParameterTypes()
    {
        List<String> types = DescriptorParser.parseParameterTypes(method().getDescriptor());
        List<SSAValue> parameters = method().getParameters();
        int receivers = parameters.size() - types.size();
        return IntStream.range(0, types.size()).mapToObj(index -> new ScriptObject().value("index", index).value("name", parameters.get(receivers + index).getName()).value("type", types.get(index))).collect(Collectors.toList());
    }

    private String getType(ScriptValue variable)
    {
        SSAValue held = variable.asJava(SSAValue.class);
        Predicate<SSAValue> wanted = held != null ? value -> value == held : variable.isNumber() ? value -> value.getId() == variable.asInt() : value -> variable.asString().equals(value.getName());
        return values().filter(wanted).findFirst().map(value -> IrNodes.nameOf(value.getType())).orElse(null);
    }

    private List<ScriptObject> findByType(ScriptValue type)
    {
        String wanted = type.asString().replace('.', '/').toLowerCase();
        return instructions().filter(instruction -> instruction.getResult() != null && instruction.getResult().getType() != null && instruction.getResult().getType().toString().toLowerCase().contains(wanted)).map(instruction -> new ScriptObject().value("variable", IrNodes.wrap(instruction.getResult())).value("instruction", instruction.getClass().getSimpleName()).value("blockId", instruction.getBlock().getId())).collect(Collectors.toList());
    }

    private static ScriptObject wrapCall(InvokeInstruction call)
    {
        return IrNodes.wrap(call).value("returnType", DescriptorParser.formatReturnType(call.getDescriptor())).value("inferredType", call.getResult() == null ? null : IrNodes.nameOf(call.getResult().getType()));
    }
}
