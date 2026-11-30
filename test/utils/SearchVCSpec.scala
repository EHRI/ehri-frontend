package utils

import controllers.base.SearchVC
import play.api.test.PlaySpecification

class SearchVCSpec extends PlaySpecification {
  "SearchVC" should {
    "generate child filters for virtual collections" in {
      SearchVC.childFilter("vc1") must_==
        """parentId:"vc1" OR ({!join from=includedUnitIds to=itemId v='itemId:"vc1"'})"""
    }

    "generate descendant filters for virtual collections" in {
      SearchVC.descendantFilter("vc1") must_==
        """ancestorIds:"vc1" OR """ +
        """({!join from=includedUnitIds to=itemId v='itemId:"vc1" OR ancestorIds:"vc1"'}) OR """ +
        """({!join from=includedUnitIds to=ancestorIds v='itemId:"vc1" OR ancestorIds:"vc1"'})"""
    }

    "escape IDs in virtual collection filters" in {
      SearchVC.childFilter("it's") must contain("""v='itemId:"it\'s"'""")
    }
  }
}
