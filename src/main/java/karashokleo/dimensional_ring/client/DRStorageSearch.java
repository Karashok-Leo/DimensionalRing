package karashokleo.dimensional_ring.client;

import com.ibm.icu.text.Transliterator;
import karashokleo.dimensional_ring.DimensionalRing;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;

import java.lang.reflect.Method;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public final class DRStorageSearch
{
    private static final class Mandarin
    {
        private static final Transliterator ICU = Transliterator.getInstance("Han-Latin");
        private static final Method JECH = matcher();

        private static Method matcher()
        {
            if (!DimensionalRing.loaded("jecharacters"))
            {
                return null;
            }
            try
            {
                return Class.forName("me.towdium.jecharacters.utils.Match").getMethod("contains", String.class, CharSequence.class);
            } catch (ReflectiveOperationException | LinkageError ex)
            {
                return null;
            }
        }
    }

    private record TextKey(String text, String pinyin, String initials)
    {
        private static TextKey of(String original)
        {
            String text = original.toLowerCase(Locale.ROOT);
            if (text.codePoints().noneMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN))
            {
                return new TextKey(text, "", "");
            }
            var latin = Normalizer.normalize(Mandarin.ICU.transliterate(text), Normalizer.Form.NFD).replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
            var initials = new StringBuilder();
            for (String word : latin.split("[^a-z]+"))
            {
                if (!word.isEmpty())
                {
                    initials.append(word.charAt(0));
                }
            }
            return new TextKey(text, latin.replaceAll("[^a-z0-9]", ""), initials.toString());
        }

        private boolean matches(String needle)
        {
            if (text.contains(needle))
            {
                return true;
            }
            if (pinyin.isEmpty())
            {
                return false;
            }
            if (Mandarin.JECH != null)
            {
                try
                {
                    if (Boolean.TRUE.equals(Mandarin.JECH.invoke(null, text, needle)))
                    {
                        return true;
                    }
                } catch (ReflectiveOperationException | LinkageError ignored)
                {
                }
            }
            String letters = needle.replace(" ", "").replace("'", "");
            return !letters.isEmpty() && (pinyin.contains(letters) || initials.contains(letters));
        }
    }

    public static final class Document
    {
        public final ItemStack item;
        private final TextKey name;
        private List<TextKey> lore;
        private String id;

        public String name()
        {
            return name.text();
        }

        public Document(ItemStack item)
        {
            this.item = item;
            name = TextKey.of(item.getName().getString());
        }

        public boolean match(String token)
        {
            if (token.isEmpty())
            {
                return true;
            }
            if (id == null)
            {
                id = Registries.ITEM.getId(item.getItem()).toString();
            }
            String needle = token.substring(1);
            return switch (token.charAt(0))
            {
                case '@' -> id.substring(0, id.indexOf(':')).contains(needle);
                case '*' -> id.contains(needle);
                case '~' -> "item".contains(needle);
                case '#' -> item.streamTags().anyMatch(t -> t.id().toString().contains(needle));
                case '&' -> item.hasNbt() && (needle.isEmpty() || item.getNbt().getKeys().stream().anyMatch(k -> k.toLowerCase(Locale.ROOT).contains(needle)));
                case '%' -> durability(item, needle);
                case '$' ->
                {
                    if (lore == null)
                    {
                        lore = item.getTooltip(MinecraftClient.getInstance().player, TooltipContext.BASIC).stream().map(t -> TextKey.of(t.getString())).toList();
                    }
                    yield lore.stream().anyMatch(t -> t.matches(needle));
                }
                default -> token.charAt(0) == '\u0001' ? name.matches(needle) : name.matches(token);
            };
        }
    }

    private record Term(String token, boolean exclude)
    {
        private boolean matches(Document doc)
        {
            return exclude != doc.match(token);
        }
    }

    private final List<List<Term>> clauses = new ArrayList<>();

    public DRStorageSearch(String text)
    {
        var field = new StringBuilder();
        var alternatives = new ArrayList<Term>();
        boolean quote = false;
        boolean negate = false;
        boolean escaped = false;
        for (int i = 0; i <= text.length(); i++)
        {
            char c = i == text.length() ? ' ' : text.charAt(i);
            if (escaped)
            {
                if (field.isEmpty() && "@*$#~&%".indexOf(c) >= 0)
                {
                    field.append('\u0001');
                }
                field.append(c);
                escaped = false;
            } else if (c == '\\' && i + 1 < text.length())
            {
                escaped = true;
            } else if (c == '"')
            {
                quote = !quote;
            } else if (i == text.length() || (!quote && (c == '|' || Character.isWhitespace(c))))
            {
                if (!field.isEmpty())
                {
                    alternatives.add(new Term(field.toString().toLowerCase(Locale.ROOT), negate));
                }
                field.setLength(0);
                negate = false;
                if (c != '|' && !alternatives.isEmpty())
                {
                    clauses.add(List.copyOf(alternatives));
                    alternatives.clear();
                }
            } else if (c == '-' && field.isEmpty() && !negate && !quote)
            {
                negate = true;
            } else
            {
                field.append(c);
            }
        }
    }

    public boolean matches(Document doc)
    {
        return clauses.stream().allMatch(choices -> choices.stream().anyMatch(term -> term.matches(doc)));
    }

    private static final Pattern COMPARE = Pattern.compile("([<>]=?|=)?(\\d{1,3})");

    private static boolean durability(ItemStack stack, String input)
    {
        if (!stack.isDamageable())
        {
            return false;
        }
        if (input.isEmpty())
        {
            return true;
        }
        var m = COMPARE.matcher(input);
        if (!m.matches())
        {
            return false;
        }
        int n = Integer.parseInt(m.group(2));
        int actual = (int) ((stack.getMaxDamage() - stack.getDamage()) * 100L / stack.getMaxDamage());
        return switch (m.group(1) == null ? "=" : m.group(1))
        {
            case ">" -> actual > n;
            case ">=" -> actual >= n;
            case "<" -> actual < n;
            case "<=" -> actual <= n;
            default -> actual == n;
        };
    }
}
