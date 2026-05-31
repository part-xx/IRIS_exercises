package iris.exercises;

import org.arend.ext.concrete.ConcreteFactory;
import org.arend.ext.concrete.expr.ConcreteExpression;
import org.arend.ext.error.TypecheckingError;
import org.arend.ext.reference.ExpressionResolver;
import org.arend.ext.typechecking.BaseMetaDefinition;
import org.arend.ext.typechecking.ContextData;
import org.arend.ext.typechecking.ExpressionTypechecker;
import org.arend.ext.typechecking.MetaResolver;
import org.arend.ext.typechecking.TypedExpression;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * `progE expr` — run the program-translator on `expr` without wrapping in
 * a binder. Translates Arend's `\let | x => M \in N` and `\case s \with {...}`
 * inside `expr` to HeapLang `App (Lam "x" …) M'` and `Case s ...` forms.
 *
 * Use at top-level when you want `\let`-semantics but don't have an enclosing
 * `program` / `recP` to do the translation for you.
 */
public class ProgEMeta extends BaseMetaDefinition implements MetaResolver {
  @Override
  public boolean @Nullable [] argumentExplicitness() {
    return new boolean[] { true };
  }

  @Override
  public @Nullable ConcreteExpression resolvePrefix(@NotNull ExpressionResolver resolver,
                                                    @NotNull ContextData contextData) {
    ConcreteFactory factory = contextData.getFactory();
    if (contextData.getArguments().isEmpty()) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "progE requires one argument (an expression)", contextData.getReferenceExpression()));
      return null;
    }
    ConcreteExpression arg = contextData.getArguments().get(0).getExpression();

    ProgramTranslator.Refs refs = ProgramTranslator.collectRefs(resolver, contextData);
    if (refs == null) return null;

    ConcreteExpression resolved = resolver.resolve(arg);
    return ProgramTranslator.translate(factory, resolved, refs);
  }

  @Override
  public @Nullable TypedExpression invokeMeta(@NotNull ExpressionTypechecker typechecker,
                                              @NotNull ContextData contextData) {
    typechecker.getErrorReporter().report(new TypecheckingError(
        "progE: typechecker invoked unexpectedly", contextData.getReferenceExpression()));
    return null;
  }
}
