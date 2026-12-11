@ci
Feature: A value a site gave by its name alone is given the key a page gives the name
  A value a site gave by its name alone — a dump, under the prefix the source says of such keys — is given the key a
  page of the site gives a value of that name, on every work of the name, in the background: in its place, once on a
  work that has the key already; never the key of a name two keys of the facet have.

  Scenario: A value given by its name is given the key a page gives the name, on every work of it
    # A dump gave the works their authors by the names: Nova of all three, the third written by Vera and Nova
    Given the site "alpha" has the works:
      | work | title | authors        |
      | nv1  | Lorem | name:Nova:Nova |
      | nv2  | Ipsum | name:Nova:Nova |
      | nv3  | Dolor | name:Vera:Vera |
    And the extension sends the works of "alpha":
      | work | title | authors                       |
      | nv3  | Dolor | name:Vera:Vera,name:Nova:Nova |
    # The site's page of the first work gives Nova her key; the other works keyed so in the background
    When the extension sends the works of "alpha":
      | work | title | authors      |
      | nv1  | Lorem | nv-nova:Nova |
    Then the work "nv2" of "alpha" is by the site's authors "name:Nova"
    When the background has run
    Then the work "nv1" of "alpha" is by the site's authors "nv-nova"
    And the work "nv2" of "alpha" is by the site's authors "nv-nova"
    And the work "nv3" of "alpha" is by the site's authors "name:Vera, nv-nova"
    # One account of the site: the one by the name, its works keyed, gone of the dictionary of the authors
    And the author "name:Nova" of "alpha" shows:
      | known | no |
    And the author "nv-nova" of "alpha" shows:
      | known | yes |

  Scenario: A work that has the key already keeps it once
    Given the site "alpha" has the works:
      | work | title | authors        |
      | nw1  | Lorem | name:Wren:Wren |
    When the site "alpha" has the works:
      | work | title | authors                     |
      | nw1  | Lorem | name:Wren:Wren,nw-wren:Wren |
    Then the work "nw1" of "alpha" is by the site's authors "nw-wren"

  Scenario: A name two keys have stays a name
    # Two accounts of the site named Twin, and a work the dump gave by the name
    Given the site "alpha" has the works:
      | work | title | authors        |
      | nx2  | Ipsum | nx-twin-1:Twin |
      | nx3  | Dolor | nx-twin-2:Twin |
      | nx1  | Lorem | name:Twin:Twin |
    # A page of the first account's work read again: its co-author added
    When the site "alpha" has the works:
      | work | title | authors                     |
      | nx2  | Ipsum | nx-twin-1:Twin,nx-ally:Ally |
    Then the work "nx1" of "alpha" is by the site's authors "name:Twin"
