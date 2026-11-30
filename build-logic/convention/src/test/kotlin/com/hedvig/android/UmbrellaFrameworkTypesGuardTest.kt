package com.hedvig.android

import assertk.assertThat
import assertk.assertions.containsExactly
import org.junit.Test

class UmbrellaFrameworkTypesGuardTest {
  @Test
  fun `lists declared classes and protocols but not forward declarations or categories`() {
    val header = """
      @class HedvigSharedUiMoney, NSError;
      @protocol HedvigSharedKotlinComparable, HedvigSharedKotlinIterator;
      @protocol HedvigSharedKotlinComparable
      @end
      @interface HedvigSharedBase : NSObject
      @end
      @interface HedvigSharedUiMoney : HedvigSharedBase
      @end
      @interface HedvigSharedUiMoney (Extensions)
      @end
      @interface HedvigSharedMutableSet<ObjectType> : NSMutableSet<ObjectType>
      @end
    """.trimIndent()

    assertThat(frameworkTypeNames(header)).containsExactly(
      "HedvigSharedBase",
      "HedvigSharedKotlinComparable",
      "HedvigSharedMutableSet",
      "HedvigSharedUiMoney",
    )
  }
}
