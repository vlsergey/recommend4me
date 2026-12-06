Feature: The settings of a site's source
  A source of no settings is not listed; a secret is never sent back, told set; a default is shown till a value is
  given, a blank giving the default again; an unknown key is refused, and a source unknown.

  Scenario: A secret never sent back, a default shown, a blank removed, an unknown key refused
    Then the settings of the sites list none of "alpha"
    And the setting "cookie" of "beta" is not set, worded by "beta:setting.cookie"
    And the setting "delay" of "beta" shows "5"
    Given the setting "cookie" of the site "beta" is " session=1 "
    And the setting "delay" of the site "beta" is "7"
    Then the setting "cookie" of "beta" is set, shown not, kept as "session=1"
    And the setting "delay" of "beta" shows "7"
    Given the setting "delay" of the site "beta" is "  "
    Then the setting "delay" of "beta" shows "5"
    And setting "nope" of "beta" is refused: no such setting
    And setting anything of "nobody" is refused: no such source
