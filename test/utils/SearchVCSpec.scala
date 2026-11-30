package utils

import controllers.base.SearchVC
import play.api.test.PlaySpecification

class SearchVCSpec extends PlaySpecification {
  "SearchVC" should {
    "generate parenthesised terms filters" in {
      SearchVC.termsFilter("itemId", Seq("a", "b")) must_== "({!terms f=itemId v='a,b'})"
    }

    "escape quotes and backslashes in terms filters" in {
      SearchVC.termsFilter("itemId", Seq("it's", "a\\b")) must_== "({!terms f=itemId v='it\\'s,a\\\\b'})"
    }
  }
}
