Feature: An author a site gave by the name alone is one with the author of that name a page gives a key of
  An author a site gave by the name alone — a dump, under the prefix the source says of such keys — is one with the
  author of that name the site's page gives a key of: merged into its normalized author as soon as the page comes,
  whatever other works the name still has, marked as merged by the name; a name no key has stays. A beta of a work is
  a person of the site: the author the dump gave by her name is she, no author of the work.

  Scenario: The key of a name merged into the key of the same name a page gives
    # A dump gave the works their authors by the names alone: Nell of two works, Ned of one
    Given the site "alpha" has the works:
      | work | title | authors        |
      | na1  | Lorem | name:Nell:Nell |
      | na2  | Ipsum | name:Nell:Nell |
      | na3  | Dolor | name:Ned:Ned   |
    # The site's page gives the first work her own key; the dump's author of the name is she
    When the extension sends the works of "alpha":
      | work | title | authors      |
      | na1  | Lorem | na-nell:Nell |
    Then the author "na-nell" of "alpha" shows:
      | accounts                     | name:Nell of alpha, na-nell of alpha |
      | name:Nell of alpha merged by | the name                             |
    # Ned's name has no key of the site: his stays as it was
    And the author "name:Ned" of "alpha" shows:
      | accounts | name:Ned of alpha |

  Scenario: The key of a name merged into the key of a beta of the same name, no author of the work
    Given the site "alpha" has the works:
      | work | title | authors      |
      | nb1  | Lorem | name:Bea:Bea |
      | nb2  | Ipsum | name:Bea:Bea |
    # The site's page of the first work: its author another, Bea its beta
    When the extension sends the works of "alpha":
      | work | title | authors    |
      | nb1  | Lorem | nb-amy:Amy |
    And the site's page of the work "nb1" of "alpha" names its beta "nb-bea" named "Bea"
    Then the author "nb-bea" of "alpha" shows:
      | accounts | name:Bea of alpha, nb-bea of alpha |
    And the work "nb1" of "alpha" is by the site's authors "nb-amy"
