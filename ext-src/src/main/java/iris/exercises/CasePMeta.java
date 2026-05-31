package iris.exercises;

import org.arend.ext.concrete.ConcreteClause;
import org.arend.ext.concrete.ConcreteFactory;
import org.arend.ext.concrete.ConcreteParameter;
import org.arend.ext.concrete.expr.ConcreteClauses;
import org.arend.ext.concrete.expr.ConcreteExpression;
import org.arend.ext.concrete.expr.ConcreteLamExpression;
import org.arend.ext.concrete.pattern.ConcretePattern;
import org.arend.ext.concrete.pattern.ConcreteReferencePattern;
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

import java.util.Collections;
import java.util.List;

/**
 * `caseP scrutinee \with { | leftPat => leftBody | rightPat => rightBody }` →
 *   Case scrutinee (Lam leftName leftBody[Var leftName/leftPat]) (Lam rightName rightBody[Var rightName/rightPat])
 *
 * Each clause pattern is a single name (or `_`). The body is wrapped in
 * `(\lam pat => body) (Var "name")` so Arend β-reduces the binder away,
 * giving HeapLang `Lam "name" body[Var "name"/pat]`.
 *
 * Caller needs `\import lang` so Case, Lam, Var resolve.
 */
public class CasePMeta extends BaseMetaDefinition implements MetaResolver {
  @Override
  public boolean @Nullable [] argumentExplicitness() {
    return new boolean[] { true };
  }

  @Override
  public boolean allowClauses() {
    return true;
  }

  @Override
  public @Nullable ConcreteExpression resolvePrefix(@NotNull ExpressionResolver resolver,
                                                    @NotNull ContextData contextData) {
    ConcreteFactory factory = contextData.getFactory();
    if (contextData.getArguments().isEmpty()) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "caseP requires a scrutinee", contextData.getReferenceExpression()));
      return null;
    }
    ConcreteClauses clauses = contextData.getClauses();
    if (clauses == null) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "caseP requires `\\with { | leftPat => left | rightPat => right }`",
          contextData.getReferenceExpression()));
      return null;
    }
    List<? extends ConcreteClause> clauseList = clauses.getClauseList();
    if (clauseList.size() != 2) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "caseP requires exactly two clauses (left then right), got " + clauseList.size(),
          contextData.getReferenceExpression()));
      return null;
    }

    ArendRef caseRef = resolver.resolveName("Case");
    ArendRef lamRef  = resolver.resolveName("Lam");
    ArendRef varRef  = resolver.resolveName("Var");
    if (caseRef == null || lamRef == null || varRef == null) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "caseP requires Case, Lam, Var in scope (\\import lang)",
          contextData.getReferenceExpression()));
      return null;
    }

    ConcreteExpression leftLam  = buildClauseLam(resolver, factory, clauseList.get(0), lamRef, varRef, "left");
    if (leftLam == null) return null;
    ConcreteExpression rightLam = buildClauseLam(resolver, factory, clauseList.get(1), lamRef, varRef, "right");
    if (rightLam == null) return null;

    ConcreteExpression resolvedScrut = resolver.resolve(contextData.getArguments().get(0).getExpression());

    return factory.app(factory.ref(caseRef),
        factory.arg(resolvedScrut, true),
        factory.arg(leftLam, true),
        factory.arg(rightLam, true));
  }

  private @Nullable ConcreteExpression buildClauseLam(@NotNull ExpressionResolver resolver,
                                                      @NotNull ConcreteFactory factory,
                                                      @NotNull ConcreteClause clause,
                                                      @NotNull ArendRef lamRef,
                                                      @NotNull ArendRef varRef,
                                                      @NotNull String label) {
    List<? extends ConcretePattern> patterns = clause.getPatterns();
    if (patterns.size() != 1) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "caseP " + label + " clause: expected one pattern, got " + patterns.size(), clause));
      return null;
    }
    ConcretePattern pat = patterns.get(0);
    if (!(pat instanceof ConcreteReferencePattern refPat)) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "caseP " + label + " clause: only simple name patterns (or `_`) are supported", clause));
      return null;
    }
    ArendRef binderRef = refPat.getRef();
    boolean isAnon = binderRef == null;
    if (isAnon) {
      binderRef = factory.local("_");
    }
    String binderName = isAnon ? "_" : binderRef.getRefName();

    ConcreteExpression body = clause.getExpression();
    if (body == null) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "caseP " + label + " clause: missing body", clause));
      return null;
    }

    // Construct (\lam binderRef => body), then resolve so binop sequences
    // inside the body become proper Apps.
    ConcreteParameter param = factory.param(true, binderRef);
    ConcreteExpression lambdaForm = factory.lam(Collections.singletonList(param), body);
    ConcreteExpression resolved = resolver.resolve(lambdaForm);
    if (!(resolved instanceof ConcreteLamExpression resolvedLam)) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "caseP " + label + " clause: failed to resolve as lambda", clause));
      return null;
    }

    // HOAS: (\lam binderRef => body') (Var "binderName")
    ConcreteExpression nameLit = factory.string(binderName);
    ConcreteExpression varCall = factory.app(factory.ref(varRef), factory.arg(nameLit, true));
    ConcreteExpression bodyApp = factory.app(resolvedLam, factory.arg(varCall, true));

    return factory.app(factory.ref(lamRef),
        factory.arg(nameLit, true), factory.arg(bodyApp, true));
  }

  @Override
  public @Nullable TypedExpression invokeMeta(@NotNull ExpressionTypechecker typechecker,
                                              @NotNull ContextData contextData) {
    typechecker.getErrorReporter().report(new TypecheckingError(
        "caseP: typechecker invoked unexpectedly", contextData.getReferenceExpression()));
    return null;
  }
}
