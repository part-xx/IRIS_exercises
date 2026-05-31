package iris.exercises;

import org.arend.ext.typechecking.BaseMetaDefinition;
import org.arend.ext.typechecking.ContextData;
import org.arend.ext.typechecking.ExpressionTypechecker;
import org.arend.ext.typechecking.TypedExpression;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Phase 1 sanity meta: takes one argument and passes it through unchanged.
 * Purpose is solely to verify the extension-class plumbing.
 */
public class ProgTestMeta extends BaseMetaDefinition {
  @Override
  public boolean @Nullable [] argumentExplicitness() {
    return new boolean[] { true };
  }

  @Override
  public @Nullable TypedExpression invokeMeta(@NotNull ExpressionTypechecker typechecker,
                                              @NotNull ContextData contextData) {
    return typechecker.typecheck(
        contextData.getArguments().get(0).getExpression(),
        contextData.getExpectedType());
  }
}
