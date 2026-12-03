/*
 * Copyright (C) 2026 Sven Kralisch.
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 *
 * This library is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this library; if not, write to the Free Software
 * Foundation, Inc., 51 Franklin Street, Fifth Floor, Boston,
 * MA 02110-1301  USA
 */
package jams.components.tools;

import jams.data.Attribute;
import jams.data.Attribute.Entity.NoSuchAttributeException;
import jams.model.JAMSComponent;
import jams.model.JAMSComponentDescription;
import jams.model.JAMSVarDescription;
import jams.model.VersionComments;

/**
 *
 * @author Sven Kralisch
 */
@JAMSComponentDescription(
        title = "EntityDataPicker",
        author = "Sven Kralisch",
        description = "Pick an attribute's value from an entity and write it to another attribute",
        date = "2026-12-03",
        version = "1.0_0"
)
@VersionComments(entries = {
    @VersionComments.Entry(version = "1.0_0", date = "2026-12-03", comment = "Initial version")
})
public class EntityDoublePicker extends JAMSComponent {

    @JAMSVarDescription(
            access = JAMSVarDescription.AccessType.READ,
            description = "Source entity collection"
    )
    public Attribute.EntityCollection entites;    
    
    @JAMSVarDescription(
            access = JAMSVarDescription.AccessType.READ,
            description = "ID of the entity to be accessed"
    )
    public Attribute.Double[] targetIDs;

    @JAMSVarDescription(
            access = JAMSVarDescription.AccessType.READ,
            description = "name of the attribute to be accessed"
    )
    public Attribute.String sourceAttributeName;

    @JAMSVarDescription(
            access = JAMSVarDescription.AccessType.WRITE,
            description = "output attribuite"
    )
    public Attribute.Double[] targetValues;
    
    public void run() {
        
        double d = -1;
        int index = 0;
        for (Attribute.Double id : targetIDs) {
            Attribute.Entity e = entites.getEntity((long) id.getValue());
            if (e == null) {
                getModel().getRuntime().println("Could not find entity with ID " + id.getValue());
            }
            try {
                d = e.getDouble(sourceAttributeName.getValue());
            } catch (NoSuchAttributeException ex) {
                getModel().getRuntime().println("Could not find attribute " + sourceAttributeName.getValue());
            }

            targetValues[index++].setValue(d);
        }
    }

}
