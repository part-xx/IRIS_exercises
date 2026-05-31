package iris.exercises;

import org.arend.ext.concrete.ConcreteFactory;
import org.arend.ext.concrete.ConcreteParameter;
import org.arend.ext.concrete.expr.ConcreteExpression;
import org.arend.ext.concrete.expr.ConcreteLamExpression;
import org.arend.ext.error.TypecheckingError;
import org.arend.ext.reference.ArendRef;
import org.arend.ext.reference.ExpressionResolver;
import org.arend.ext.typechecking.BaseMetaDefinition;
import org.arend.ext.typechecking.ContextData;
import org.arend.ext.typechecking.ExpressionTypechecker;
import org.arend.ext.typechecking.MetaResolver;
import org.arend.ext.typechecking.TypedExpression;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * `program (\lam x1 ... xN => body)` →
 *   nested HeapLang Lam "xi" with HOAS substitution, AND recursive translation
 *   of `\let` and `\case` inside the body (delegated to ProgramTranslator).
 *
 * For recursive functions, use `recP` instead.
 */
public class ProgramMeta extends BaseMetaDefinition implements MetaResolver {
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
          "program requires one argument (a lambda)", contextData.getReferenceExpression()));
      return null;
    }
    ConcreteExpression arg = contextData.getArguments().get(0).getExpression();

    ProgramTranslator.Refs refs = ProgramTranslator.collectRefs(resolver, contextData);
    if (refs == null) return null;

    ConcreteExpression resolvedLam = resolver.resolve(arg);
    if (!(resolvedLam instanceof ConcreteLamExpression rLam)) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "program: resolved argument is not a lambda", arg));
      return null;
    }

    List<String> binderNames = new ArrayList<>();
    for (ConcreteParameter param : rLam.getParameters()) {
      for (ArendRef ref : param.getRefList()) {
        binderNames.add(ref == null ? "_" : ref.getRefName());
      }
    }
    if (binderNames.isEmpty()) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "program's lambda must have at least one parameter", arg));
      return null;
    }

    ConcreteExpression translatedBody = ProgramTranslator.translate(factory, rLam.getBody(), refs);
    ConcreteExpression rebuilt = factory.lam(rLam.getParameters(), translatedBody);

    // HOAS: (\lam x1 ... xN => body) (Var "x1") ... (Var "xN")
    List<ConcreteExpression> nameLits = new ArrayList<>(binderNames.size());
    ConcreteExpression bodyApp = rebuilt;
    for (String name : binderNames) {
      ConcreteExpression lit = factory.string(name);
      nameLits.add(lit);
      ConcreteExpression varCall = factory.app(factory.ref(refs.var), factory.arg(lit, true));
      bodyApp = factory.app(bodyApp, factory.arg(varCall, true));
    }
    ConcreteExpression result = bodyApp;
    for (int i = binderNames.size() - 1; i >= 0; i--) {
      result = factory.app(factory.ref(refs.lam),
          factory.arg(nameLits.get(i), true),
          factory.arg(result, true));
    }
    return result;
  }

  @Override
  public @Nullable TypedExpression invokeMeta(@NotNull ExpressionTypechecker typechecker,
                                              @NotNull ContextData contextData) {
    typechecker.getErrorReporter().report(new TypecheckingError(
        "program: typechecker invoked unexpectedly", contextData.getReferenceExpression()));
    return null;
  }
}
