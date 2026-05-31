package iris.exercises;

import org.arend.ext.ArendExtension;
import org.arend.ext.DefinitionContributor;
import org.arend.ext.concrete.ConcreteFactory;
import org.arend.ext.concrete.definition.ConcreteMetaDefinition;
import org.arend.ext.module.ModulePath;
import org.arend.ext.reference.MetaRef;
import org.arend.ext.reference.Precedence;
import org.arend.ext.typechecking.MetaDefinition;
import org.arend.ext.typechecking.MetaResolver;
import org.arend.ext.typechecking.meta.TrivialMetaTypechecker;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;

import static org.arend.ext.prettyprinting.doc.DocFactory.text;

@SuppressWarnings("unused")
public class IrisExtension implements ArendExtension {
  private ConcreteFactory factory;

  @Override
  public void setConcreteFactory(@NotNull ConcreteFactory factory) {
    this.factory = factory;
  }

  private ConcreteMetaDefinition makeDef(ModulePath modulePath, String name, MetaDefinition definition) {
    MetaResolver resolver = definition instanceof MetaResolver ? (MetaResolver) definition : null;
    MetaRef ref = factory.metaRef(
        factory.moduleRef(modulePath), name, Precedence.DEFAULT,
        null, null, resolver, new TrivialMetaTypechecker(definition));
    return factory.metaDef(ref, Collections.emptyList(), null);
  }

  /** Register a meta with a primary ASCII name and a unicode alias (e.g. "BIExists" / "∃"). */
  private ConcreteMetaDefinition makeAliasedDef(ModulePath modulePath, String name, String alias,
                                                 MetaDefinition definition) {
    MetaResolver resolver = definition instanceof MetaResolver ? (MetaResolver) definition : null;
    MetaRef ref = factory.metaRef(
        factory.moduleRef(modulePath), name, Precedence.DEFAULT,
        alias, Precedence.DEFAULT, resolver, new TrivialMetaTypechecker(definition));
    return factory.metaDef(ref, Collections.emptyList(), null);
  }

  @Override
  public void declareDefinitions(@NotNull DefinitionContributor contributor) {
    // -----------------------------------------------------------------------
    // Program DSL (λref,conc) — synthesised module "Program".
    // Each meta translates Arend-native binders / let / case into the HOAS-
    // encoded HeapLang AST from lang.ard (Lam "name" / Var "name" / App / …).
    // -----------------------------------------------------------------------
    ModulePath progMod = new ModulePath("Program");
    contributor.declare(text("Identity passthrough — sanity check that the extension loaded."),
        makeDef(progMod, "progTest", new ProgTestMeta()));
    contributor.declare(text("program (\\lam x1 … xN => body) → nested Lam \"xi\" with HOAS substitution."),
        makeDef(progMod, "program", new ProgramMeta()));
    contributor.declare(text("programV (\\lam x1 … => body) — value form, wraps the outer binder in Val (LamV …)."),
        makeDef(progMod, "programV", new ProgramVMeta()));
    contributor.declare(text("progE expr — walk Arend \\let / \\case inside expr, translating to App+Lam / Case."),
        makeDef(progMod, "progE", new ProgEMeta()));
    contributor.declare(text("recP (\\lam f x … => body) → Rec \"f\" \"x\" (Lam \"…\" body) with HOAS substitution."),
        makeDef(progMod, "recP", new RecPMeta()));
    contributor.declare(text("letP v (\\lam x => body) → App (Lam \"x\" body) v."),
        makeDef(progMod, "letP", new LetPMeta()));
    contributor.declare(text("caseP s (\\lam x => l) (\\lam y => r) → Case s (Lam \"x\" l) (Lam \"y\" r)."),
        makeDef(progMod, "caseP", new CasePMeta()));
    contributor.declare(text("lit n → Val (LitV (LitInt n))."),
        makeDef(progMod, "lit", new LitMeta()));

    // -----------------------------------------------------------------------
    // BI DSL — synthesised module "BIDsl".
    // -----------------------------------------------------------------------
    ModulePath biMod = new ModulePath("BIDsl");
    contributor.declare(text("BI exists: `∃ (x : T) … body` → exists T (\\lam x => … body)."),
        makeAliasedDef(biMod, "BIExists", "∃", new ExistsMeta()));
    contributor.declare(text("BI forall: `∀ (x : T) … body` → forall T (\\lam x => … body)."),
        makeAliasedDef(biMod, "BIForall", "∀", new ForallMeta()));
    contributor.declare(text("bi-prove (\\lam hyp => body) → \\lam n a hv hyp => body' — strips the (n, a, hv) uPred-proof boilerplate AND wraps tuple patterns in any \\case inside body with the TruncP `inP` constructor. Caller needs `\\import Logic` for `inP`."),
        makeDef(biMod, "bi-prove", new BiProveMeta()));
  }
}
