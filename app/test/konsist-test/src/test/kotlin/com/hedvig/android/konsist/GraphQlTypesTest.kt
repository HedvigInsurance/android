package com.hedvig.android.konsist

import com.lemonappdev.konsist.api.declaration.KoBaseDeclaration
import com.lemonappdev.konsist.api.declaration.KoClassDeclaration
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import com.lemonappdev.konsist.api.declaration.KoFunctionDeclaration
import com.lemonappdev.konsist.api.declaration.KoInterfaceDeclaration
import com.lemonappdev.konsist.api.declaration.KoObjectDeclaration
import com.lemonappdev.konsist.api.declaration.KoPropertyDeclaration
import com.lemonappdev.konsist.api.declaration.KoTypeAliasDeclaration
import com.lemonappdev.konsist.api.provider.KoContainingDeclarationProvider
import com.lemonappdev.konsist.api.provider.KoNameProvider
import com.lemonappdev.konsist.api.provider.modifier.KoVisibilityModifierProvider
import com.lemonappdev.konsist.api.verify.assertEmpty
import org.junit.Assert
import org.junit.Test

/**
 * Apollo-generated `octopus.*` types stay inside internal data-layer classes. A public declaration whose signature
 * names one is reported.
 *
 * The check reads source text, not resolved types: it sees a type named in a signature, either fully qualified or
 * through an `import octopus.…`, and misses one reached through an inferred type or a typealias declared elsewhere.
 */
class GraphQlTypesTest {
  private val violations by lazy {
    shippedScope.files.flatMap { file ->
      val octopusType = file.octopusTypeReference()
      file.declarations(includeNested = true, includeLocal = false)
        .filter { it.isEffectivelyPublic() && octopusType.containsMatchIn(it.signatureText()) }
        .filterIsInstance<KoNameProvider>()
        .map { file to it }
    }
  }

  @Test
  fun `public signatures do not mention Apollo-generated types`() {
    violations
      .filterNot { (file, declaration) -> "${file.moduleRelativePath()}#${declaration.name}" in knownViolations }
      .map { (_, declaration) -> declaration }
      .assertEmpty(additionalMessage = "Map the GraphQL response to a project-owned type in the internal impl.")
  }

  @Test
  fun `known violations are still violations`() {
    val current = violations.map { (file, declaration) -> "${file.moduleRelativePath()}#${declaration.name}" }.toSet()
    Assert.assertEquals(
      "Fixed entries must be removed from knownViolations, so that they cannot come back unnoticed.",
      emptySet<String>(),
      knownViolations - current,
    )
  }

  private fun KoFileDeclaration.moduleRelativePath(): String = "$moduleName/$name.kt"

  /** Matches `octopus.` and the simple name (or alias) of every `octopus` import of this file. */
  private fun KoFileDeclaration.octopusTypeReference(): Regex {
    val importedNames = imports
      .filter { it.name.startsWith("octopus.") }
      .map { import -> import.text.substringAfter(" as ", "").trim().ifEmpty { import.name.substringAfterLast('.') } }
    val alternatives = listOf("""\boctopus\.""") + importedNames.map { """(?<![\w.])${Regex.escape(it)}\b""" }
    return Regex(alternatives.joinToString("|"))
  }

  private fun KoBaseDeclaration.isEffectivelyPublic(): Boolean {
    var declaration: KoBaseDeclaration? = this
    while (declaration != null && declaration !is KoFileDeclaration) {
      if (declaration is KoVisibilityModifierProvider && !declaration.hasPublicOrDefaultModifier) return false
      declaration = (declaration as? KoContainingDeclarationProvider)?.containingDeclaration
    }
    return true
  }

  private fun KoBaseDeclaration.signatureText(): String = when (this) {
    is KoFunctionDeclaration -> listOfNotNull(receiverType?.text, returnType?.text) + parameters.map { it.type.text }
    is KoPropertyDeclaration -> listOfNotNull(receiverType?.text, type?.text)
    is KoClassDeclaration -> parents().map { it.name } + publicConstructorParameterTypes()
    is KoInterfaceDeclaration -> parents().map { it.name }
    is KoObjectDeclaration -> parents().map { it.name }
    is KoTypeAliasDeclaration -> listOf(type.text)
    else -> emptyList()
  }.joinToString(" ")

  private fun KoClassDeclaration.publicConstructorParameterTypes(): List<String> {
    val constructor = primaryConstructor ?: return emptyList()
    if (!constructor.hasPublicOrDefaultModifier) return emptyList()
    return constructor.parameters.map { it.type.text }
  }

  private companion object {
    /** Violations that predate this test, as `module/File.kt#declaration`. Remove an entry when fixing it. */
    val knownViolations = setOf(
      "app/core/core-ui-data/UiCurrencyCode.kt#fromCurrencyCode",
      "app/core/core-ui-data/UiMoney.kt#fromMoneyFragment",
      "app/core/core-ui-data/UiMoney.kt#fromItemCostFragment",
      "app/core/core-ui-data/UiNullableMoney.kt#fromMoneyFragment",
      "app/data/data-cross-sell-after-claim-closed/CrossSellAfterClaimClosedRepository.kt#acknowledgeClaimClosedStatus",
      "app/data/data-paying-member/PayinAccount.kt#toPayinAccount",
      "app/data/data-product-variant/data-product-variant-public/AddonVariant.kt#toAddonVariant",
      "app/data/data-product-variant/data-product-variant-public/ProductVariant.kt#InsuranceVariantDocument",
      "app/data/data-product-variant/data-product-variant-public/ProductVariant.kt#type",
      "app/data/data-product-variant/data-product-variant-public/ProductVariant.kt#toProductVariant",
      "app/data/data-product-variant/data-product-variant-public/ProductVariant.kt#toDocumentType",
      "app/feature/feature-payments/MemberCharge.kt#MemberCharge",
      "app/feature/feature-payments/MemberCharge.kt#status",
      "app/shared/forever-ui/ForeverRepository.kt#getReferralsData",
      "app/ui/claim-status/ClaimPillType.kt#fromPartnerClaim",
      "app/ui/claim-status/ClaimPillType.kt#fromClaimFragment",
      "app/ui/claim-status/ClaimProgressSegment.kt#fromPartnerClaim",
      "app/ui/claim-status/ClaimProgressSegment.kt#fromClaimFragment",
      "app/ui/claim-status/ClaimStatusCardUiState.kt#fromPartnerClaim",
      "app/ui/claim-status/ClaimStatusCardUiState.kt#fromClaimStatusCardsQuery",
    )
  }
}
