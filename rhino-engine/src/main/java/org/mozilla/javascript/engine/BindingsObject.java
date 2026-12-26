/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.javascript.engine;

import java.util.ArrayList;
import java.util.Arrays;
import javax.script.Bindings;
import org.mozilla.javascript.CompoundOperationMap;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.ScriptRuntime;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;
import org.mozilla.javascript.VarScope;
import org.mozilla.javascript.Wrapper;

/**
 * This class makes the Bindings object into a Scriptable. That way, we can query and modify the
 * contents of the Bindings on demand.
 */
public class BindingsObject extends ScriptableObject {
    private final Bindings bindings;
    private final VarScope parentScope;

    BindingsObject(VarScope parentScope, Bindings bindings) {
        if (bindings == null) {
            throw new IllegalArgumentException("Bindings must not be null");
        }
        this.bindings = bindings;
        this.parentScope = parentScope;
    }

    @Override
    public String getClassName() {
        return "BindingsObject";
    }

    @Override
    public Object get(String name, Scriptable start) {
        if (!bindings.containsKey(name)) {
            return Scriptable.NOT_FOUND;
        }
        return Context.javaToJS(bindings.get(name), parentScope);
    }

    @Override
    public void put(String name, Scriptable start, Object value) {
        bindings.put(name, value instanceof Wrapper ? ((Wrapper) value).unwrap() : value);
    }

    @Override
    public boolean delete(String name) {
        if (!super.delete(name)) {
            return false;
        }
        if (!name.isEmpty()) {
            bindings.remove(name);
        }
        return true;
    }

    @Override
    public boolean has(String name, Scriptable start) {
        return bindings.containsKey(name);
    }

    @Override
    protected Object[] getIds(
            CompoundOperationMap<Scriptable> map, boolean getNonEnumerable, boolean getSymbols) {
        if (map.isEmpty()) {
            return bindings.keySet().toArray();
        }
        var ids = new ArrayList<>(Arrays.asList(super.getIds(map, getNonEnumerable, getSymbols)));
        for (String name : bindings.keySet()) {
            // A slot already accounts for this name, including when filtered out as non-enumerable.
            var key = ScriptRuntime.toStringIdOrIndex(name);
            var slot =
                    key.getStringId() == null
                            ? map.query(null, key.getIndex())
                            : map.query(key.getStringId(), 0);
            if (slot == null) {
                ids.add(name);
            }
        }
        return ids.toArray();
    }

    @Override
    protected DescriptorInfo getOwnPropertyDescriptor(Context cx, Object id) {
        var desc = super.getOwnPropertyDescriptor(cx, id);
        if (!(id instanceof String name)
                || name.isEmpty()
                || (desc != null
                        && (desc.isAccessorDescriptor()
                                || ScriptRuntime.toStringIdOrIndex(name).getStringId() == null))) {
            return desc;
        }
        Object value = get(name, this);
        if (value == NOT_FOUND) {
            return desc;
        }
        if (desc == null) {
            return buildDataDescriptor(value, EMPTY);
        }
        // A global var stores its attributes in a slot but its value in the bindings.
        desc.value = value;
        return desc;
    }
}
